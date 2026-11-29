package com.plusultra.client.costume;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;

/**
 * A costume loaded from a Bedrock ".geo.json" model. All bones and cubes are baked once into quads (the models
 * are static), grouped by the body part they are attached to. Drawing is then a plain loop over the quads.
 *
 * Coordinates: the model is y-up with the feet at y = 0. The top-level bones armorHead, armorBody, ... have their
 * pivots exactly where the matching humanoid model parts have theirs, so every quad is stored relative to that pivot
 * (with y flipped) and drawn after the vanilla part transform has been applied.
 */
public final class GeoCostume {

    public enum Part {
        HEAD("armorHead", EquipmentSlot.HEAD, null),
        BODY("armorBody", EquipmentSlot.CHEST, null),
        LEFT_ARM("armorLeftArm", EquipmentSlot.CHEST, null),
        RIGHT_ARM("armorRightArm", EquipmentSlot.CHEST, null),
        LEFT_LEG("armorLeftLeg", EquipmentSlot.LEGS, null),
        RIGHT_LEG("armorRightLeg", EquipmentSlot.LEGS, null),
        LEFT_BOOT("armorLeftBoot", EquipmentSlot.FEET, "armorLeftLeg"),
        RIGHT_BOOT("armorRightBoot", EquipmentSlot.FEET, "armorRightLeg");

        final String bone;
        final EquipmentSlot slot;
        /** Boots hang off the leg part; the leg bone's pivot is their reference point. */
        final String pivotBone;

        Part(String bone, EquipmentSlot slot, String pivotBone) {
            this.bone = bone;
            this.slot = slot;
            this.pivotBone = pivotBone == null ? bone : pivotBone;
        }

        ModelPart of(HumanoidModel<?> model) {
            return switch (this) {
                case HEAD -> model.head;
                case BODY -> model.body;
                case LEFT_ARM -> model.leftArm;
                case RIGHT_ARM -> model.rightArm;
                case LEFT_LEG, LEFT_BOOT -> model.leftLeg;
                default -> model.rightLeg;
            };
        }
    }

    /** One face: 4 corners (x,y,z) then 4 uv pairs then the normal. 12 + 8 + 3 floats. */
    private static final int QUAD = 23;

    private final ResourceLocation texture;
    private final List<float[]>[] quads;
    private final double[][] pivots = new double[Part.values().length][];

    @SuppressWarnings("unchecked")
    private GeoCostume(ResourceLocation texture) {
        this.texture = texture;
        this.quads = new List[Part.values().length];
        for (int i = 0; i < quads.length; i++) quads[i] = new ArrayList<>();
    }

    public ResourceLocation texture() {
        return texture;
    }

    // ================================================================== drawing

    public void render(EquipmentSlot slot, HumanoidModel<?> model, PoseStack poseStack, VertexConsumer vc,
                       int light, int overlay) {
        for (Part part : Part.values()) {
            if (part.slot != slot) continue;
            List<float[]> list = quads[part.ordinal()];
            if (list.isEmpty()) continue;
            double[] pv = pivots[part.ordinal()];
            poseStack.pushPose();
            part.of(model).translateAndRotate(poseStack);
            PoseStack.Pose pose = poseStack.last();
            for (float[] q : list) {
                for (int i = 0; i < 4; i++) {
                    float x = (float) ((q[i * 3] - pv[0]) / 16.0);
                    float y = (float) ((pv[1] - q[i * 3 + 1]) / 16.0);
                    float z = (float) ((q[i * 3 + 2] - pv[2]) / 16.0);
                    vc.addVertex(pose, x, y, z)
                            .setColor(-1)
                            .setUv(q[12 + i * 2], q[13 + i * 2])
                            .setOverlay(overlay)
                            .setLight(light)
                            .setNormal(pose, q[20], -q[21], q[22]);
                }
            }
            poseStack.popPose();
        }
    }

    // ================================================================== baking

    private static final class Bone {
        String name;
        String parent;
        double[] pivot = {0, 0, 0};
        double[] rotation = {0, 0, 0};
        JsonArray cubes;
    }

    public static GeoCostume parse(JsonObject root, ResourceLocation texture) {
        GeoCostume out = new GeoCostume(texture);
        JsonObject geo = root.getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject();
        JsonObject desc = geo.getAsJsonObject("description");
        double tw = desc.has("texture_width") ? desc.get("texture_width").getAsDouble() : 64;
        double th = desc.has("texture_height") ? desc.get("texture_height").getAsDouble() : 64;

        Map<String, Bone> bones = new HashMap<>();
        for (JsonElement e : geo.getAsJsonArray("bones")) {
            JsonObject o = e.getAsJsonObject();
            Bone b = new Bone();
            b.name = o.get("name").getAsString();
            b.parent = o.has("parent") ? o.get("parent").getAsString() : null;
            if (o.has("pivot")) b.pivot = vec(o.getAsJsonArray("pivot"));
            if (o.has("rotation")) b.rotation = vec(o.getAsJsonArray("rotation"));
            b.cubes = o.has("cubes") ? o.getAsJsonArray("cubes") : new JsonArray();
            bones.put(b.name, b);
        }

        for (Part part : Part.values()) {
            Bone pb = bones.get(part.pivotBone);
            if (pb == null && part.pivotBone.equals(part.bone)) continue;
            out.pivots[part.ordinal()] = pb != null ? pb.pivot : defaultPivot(part);
        }

        Map<String, double[]> matrices = new HashMap<>();
        for (Bone b : bones.values()) {
            Part part = partOf(top(b, bones));
            if (part == null || out.pivots[part.ordinal()] == null) continue;
            double[] mb = matrix(b, bones, matrices);
            for (JsonElement ce : b.cubes) {
                bakeCube(out, part, ce.getAsJsonObject(), mb, tw, th);
            }
        }
        return out;
    }

    private static double[] defaultPivot(Part part) {
        return switch (part) {
            case LEFT_BOOT -> new double[]{1.9, 12, 0};
            case RIGHT_BOOT -> new double[]{-1.9, 12, 0};
            default -> new double[]{0, 24, 0};
        };
    }

    private static Part partOf(String boneName) {
        for (Part p : Part.values()) if (p.bone.equals(boneName)) return p;
        return null;
    }

    private static String top(Bone b, Map<String, Bone> bones) {
        Bone cur = b;
        int guard = 0;
        while (cur.parent != null && bones.containsKey(cur.parent) && guard++ < 64) cur = bones.get(cur.parent);
        return cur.name;
    }

    private static double[] matrix(Bone b, Map<String, Bone> bones, Map<String, double[]> memo) {
        double[] m = memo.get(b.name);
        if (m != null) return m;
        double[] base = identity();
        if (b.parent != null && bones.containsKey(b.parent) && !b.parent.equals(b.name)) {
            base = matrix(bones.get(b.parent), bones, memo);
        }
        m = mul(base, about(rotation(b.rotation[0], b.rotation[1], b.rotation[2]), b.pivot[0], b.pivot[1], b.pivot[2]));
        memo.put(b.name, m);
        return m;
    }

    private static void bakeCube(GeoCostume out, Part part, JsonObject c, double[] mb, double tw, double th) {
        double[] o = vec(c.getAsJsonArray("origin"));
        double[] s = vec(c.getAsJsonArray("size"));
        double inflate = c.has("inflate") ? c.get("inflate").getAsDouble() : 0.0;
        double[] mn = {o[0] - inflate, o[1] - inflate, o[2] - inflate};
        double[] mx = {o[0] + s[0] + inflate, o[1] + s[1] + inflate, o[2] + s[2] + inflate};

        double[] t = mb;
        if (c.has("rotation")) {
            double[] cr = vec(c.getAsJsonArray("rotation"));
            double[] cp = c.has("pivot") ? vec(c.getAsJsonArray("pivot")) : new double[]{0, 0, 0};
            t = mul(mb, about(rotation(cr[0], cr[1], cr[2]), cp[0], cp[1], cp[2]));
        }
        if (!c.has("uv") || !c.get("uv").isJsonObject()) return; // box-UV cubes are not used by these models

        JsonObject uv = c.getAsJsonObject("uv");
        for (String face : new String[]{"north", "south", "east", "west", "up", "down"}) {
            if (!uv.has(face) || !uv.get(face).isJsonObject()) continue;
            JsonObject f = uv.getAsJsonObject(face);
            if (!f.has("uv") || !f.has("uv_size")) continue;
            double[] fuv = vec(f.getAsJsonArray("uv"));
            double[] fsz = vec(f.getAsJsonArray("uv_size"));
            if (fsz[0] == 0 && fsz[1] == 0) continue;

            double[][] corners = corners(face, mn, mx);
            double[] n = normal(face);
            float[] q = new float[QUAD];
            double[][] us = {{fuv[0], fuv[1]}, {fuv[0] + fsz[0], fuv[1]},
                    {fuv[0] + fsz[0], fuv[1] + fsz[1]}, {fuv[0], fuv[1] + fsz[1]}};
            for (int i = 0; i < 4; i++) {
                double[] p = apply(t, corners[i][0], corners[i][1], corners[i][2]);
                q[i * 3] = (float) p[0];
                q[i * 3 + 1] = (float) p[1];
                q[i * 3 + 2] = (float) p[2];
                q[12 + i * 2] = (float) (us[i][0] / tw);
                q[13 + i * 2] = (float) (us[i][1] / th);
            }
            double[] nn = applyDir(t, n[0], n[1], n[2]);
            q[20] = (float) nn[0];
            q[21] = (float) nn[1];
            q[22] = (float) nn[2];
            out.quads[part.ordinal()].add(q);
        }
    }

    /** Corners in the order top-left, top-right, bottom-right, bottom-left as seen from outside the cube. */
    private static double[][] corners(String face, double[] mn, double[] mx) {
        double x0 = mn[0], y0 = mn[1], z0 = mn[2], x1 = mx[0], y1 = mx[1], z1 = mx[2];
        return switch (face) {
            case "north" -> new double[][]{{x1, y1, z0}, {x0, y1, z0}, {x0, y0, z0}, {x1, y0, z0}};
            case "south" -> new double[][]{{x0, y1, z1}, {x1, y1, z1}, {x1, y0, z1}, {x0, y0, z1}};
            case "east" -> new double[][]{{x1, y1, z1}, {x1, y1, z0}, {x1, y0, z0}, {x1, y0, z1}};
            case "west" -> new double[][]{{x0, y1, z0}, {x0, y1, z1}, {x0, y0, z1}, {x0, y0, z0}};
            case "up" -> new double[][]{{x0, y1, z0}, {x1, y1, z0}, {x1, y1, z1}, {x0, y1, z1}};
            default -> new double[][]{{x0, y0, z1}, {x1, y0, z1}, {x1, y0, z0}, {x0, y0, z0}};
        };
    }

    private static double[] normal(String face) {
        return switch (face) {
            case "north" -> new double[]{0, 0, -1};
            case "south" -> new double[]{0, 0, 1};
            case "east" -> new double[]{1, 0, 0};
            case "west" -> new double[]{-1, 0, 0};
            case "up" -> new double[]{0, 1, 0};
            default -> new double[]{0, -1, 0};
        };
    }

    // ================================================================== tiny matrix math (row-major 4x4)

    /** Reads a JSON number array; always returns at least 3 entries (missing ones are 0), so 2-value UVs work too. */
    private static double[] vec(JsonArray a) {
        double[] v = new double[Math.max(3, a.size())];
        for (int i = 0; i < a.size(); i++) v[i] = a.get(i).getAsDouble();
        return v;
    }

    private static double[] identity() {
        return new double[]{1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1};
    }

    private static double[] mul(double[] a, double[] b) {
        double[] r = new double[16];
        for (int i = 0; i < 4; i++) {
            for (int j = 0; j < 4; j++) {
                double s = 0;
                for (int k = 0; k < 4; k++) s += a[i * 4 + k] * b[k * 4 + j];
                r[i * 4 + j] = s;
            }
        }
        return r;
    }

    /** Rotation in the GeckoLib convention: angles (-rx, -ry, rz) in degrees, matrix Rz * Ry * Rx. */
    private static double[] rotation(double rx, double ry, double rz) {
        double ax = Math.toRadians(-rx), ay = Math.toRadians(-ry), az = Math.toRadians(rz);
        double[] rX = {1, 0, 0, 0, 0, Math.cos(ax), -Math.sin(ax), 0, 0, Math.sin(ax), Math.cos(ax), 0, 0, 0, 0, 1};
        double[] rY = {Math.cos(ay), 0, Math.sin(ay), 0, 0, 1, 0, 0, -Math.sin(ay), 0, Math.cos(ay), 0, 0, 0, 0, 1};
        double[] rZ = {Math.cos(az), -Math.sin(az), 0, 0, Math.sin(az), Math.cos(az), 0, 0, 0, 0, 1, 0, 0, 0, 0, 1};
        return mul(mul(rZ, rY), rX);
    }

    /** v' = R (v - pivot) + pivot */
    private static double[] about(double[] r, double px, double py, double pz) {
        double[] m = r.clone();
        m[3] = px - (r[0] * px + r[1] * py + r[2] * pz);
        m[7] = py - (r[4] * px + r[5] * py + r[6] * pz);
        m[11] = pz - (r[8] * px + r[9] * py + r[10] * pz);
        return m;
    }

    private static double[] apply(double[] m, double x, double y, double z) {
        return new double[]{
                m[0] * x + m[1] * y + m[2] * z + m[3],
                m[4] * x + m[5] * y + m[6] * z + m[7],
                m[8] * x + m[9] * y + m[10] * z + m[11]};
    }

    private static double[] applyDir(double[] m, double x, double y, double z) {
        return new double[]{
                m[0] * x + m[1] * y + m[2] * z,
                m[4] * x + m[5] * y + m[6] * z,
                m[8] * x + m[9] * y + m[10] * z};
    }
}
