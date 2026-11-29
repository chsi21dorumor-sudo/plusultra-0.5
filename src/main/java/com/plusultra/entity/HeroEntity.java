package com.plusultra.entity;

import com.plusultra.core.ModSounds;
import com.plusultra.costume.Costumes;
import com.plusultra.quirk.Fx;
import com.plusultra.quirk.FxType;
import java.util.List;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * A friendly pro hero. Fights monsters and villains with its signature Quirk moves, never attacks players unless
 * hurt by one, always spawns in its costume. Right-click to hear it speak.
 */
public class HeroEntity extends PathfinderMob {

    public enum Kind {
        //    id          skin            costume          scale health dmg speed armor color     aura quote
        DEKU("deku", "hero_deku", "midoriya_ver1", 1.00f, 90, 6, 0.32, 4, 0x7CFC00, 0,
                "Plus Ultra! I won't let anyone get hurt!"),
        BAKUGO("bakugo", "hero_bakugo", "bakugo_ver1", 1.00f, 80, 7, 0.34, 3, 0xFF8C1A, 1,
                "Get out of my way, extras! I'm gonna win!"),
        TODOROKI("todoroki", "hero_todoroki", "todoroki_ver1", 1.00f, 90, 6, 0.30, 4, 0x9FE8FF, 10,
                "I'll fight with my own power."),
        OCHACO("ochaco", "hero_ochaco", "uraraka_ver1", 1.00f, 70, 4, 0.30, 2, 0xFFB6C1, 3,
                "I'll do my best, you do yours!"),
        ALL_MIGHT("all_might", "hero_allmight", "allmight", 1.12f, 220, 12, 0.34, 8, 0xFFD700, 0,
                "Fear not! I AM HERE!");

        public final String id;
        public final String texture;
        public final String costume;
        public final float scale;
        public final double health;
        public final double damage;
        public final double speed;
        public final double armor;
        public final int color;
        public final int aura;
        public final String quote;

        Kind(String id, String texture, String costume, float scale, double health, double damage, double speed,
             double armor, int color, int aura, String quote) {
            this.id = id;
            this.texture = texture;
            this.costume = costume;
            this.scale = scale;
            this.health = health;
            this.damage = damage;
            this.speed = speed;
            this.armor = armor;
            this.color = color;
            this.aura = aura;
            this.quote = quote;
        }
    }

    private final Kind kind;
    private int cooldown = 0;
    private int combo = 0;
    private boolean novaUsed = false;

    public HeroEntity(EntityType<? extends HeroEntity> type, Level level, Kind kind) {
        super(type, level);
        this.kind = kind;
    }

    public Kind kind() {
        return kind;
    }

    public static AttributeSupplier.Builder createAttributes(Kind k) {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, k.health)
                .add(Attributes.MOVEMENT_SPEED, k.speed)
                .add(Attributes.ATTACK_DAMAGE, k.damage)
                .add(Attributes.ARMOR, k.armor)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.5)
                .add(Attributes.FOLLOW_RANGE, 32.0);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.2, true));
        this.goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.8));
        this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 8.0f));
        this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));
        this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Monster.class, 10, true, false,
                e -> !(e instanceof HeroEntity)));
    }

    // ------------------------------------------------------------------ costume and spawning

    @Nullable
    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty,
                                        MobSpawnType reason, @Nullable SpawnGroupData spawnData) {
        SpawnGroupData data = super.finalizeSpawn(level, difficulty, reason, spawnData);
        setPersistenceRequired();
        Costumes.equip(this, kind.costume);
        return data;
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return false;
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (hand == InteractionHand.MAIN_HAND) {
            if (!level().isClientSide) {
                player.sendSystemMessage(Component.literal("<" + getName().getString() + "> " + kind.quote));
            }
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        return super.mobInteract(player, hand);
    }

    // ------------------------------------------------------------------ combat

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        if (!(level() instanceof ServerLevel sl)) return;

        // Costumes also get applied to heroes created by /summon or older saves.
        if (tickCount % 40 == 0 && !Costumes.isDressed(this)) Costumes.equip(this, kind.costume);

        LivingEntity target = getTarget();
        if (target == null || !target.isAlive()) return;
        if (tickCount % 60 == 0) {
            Fx.play(FxType.AURA).src(this).rgb(kind.color).n(70).m(kind.aura).send(this);
        }
        if (cooldown > 0) {
            cooldown--;
            return;
        }
        double d = distanceTo(target);
        if (d > 18) return;
        switch (kind) {
            case DEKU -> deku(sl, target, d);
            case BAKUGO -> bakugo(sl, target, d);
            case TODOROKI -> todoroki(sl, target);
            case OCHACO -> ochaco(sl, target);
            case ALL_MIGHT -> allMight(sl, target, d);
        }
    }

    private boolean isEnemy(LivingEntity e) {
        return e != this && e.isAlive() && e instanceof Monster && !(e instanceof HeroEntity);
    }

    private List<LivingEntity> enemiesNear(Vec3 c, double r) {
        return level().getEntitiesOfClass(LivingEntity.class, new AABB(c, c).inflate(r),
                e -> isEnemy(e) && e.position().distanceTo(c) <= r);
    }

    private Vec3 flatDir(LivingEntity t) {
        Vec3 d = t.position().subtract(position());
        return new Vec3(d.x, 0, d.z).normalize();
    }

    private void strike(LivingEntity e, float damage, Vec3 dir, double horizontal, double vertical) {
        e.hurt(damageSources().mobAttack(this), damage);
        e.push(dir.x * horizontal, vertical, dir.z * horizontal);
        e.hurtMarked = true;
    }

    private void sound(Supplier<SoundEvent> s, float pitch) {
        level().playSound(null, getX(), getY(), getZ(), s.get(), SoundSource.NEUTRAL, 1.0f, pitch);
    }

    /** Jumps at a far target using the Delaware leap. Returns true if it jumped. */
    private boolean leapAt(ServerLevel sl, LivingEntity target, double distance) {
        if (distance <= 6) return false;
        Vec3 dir = flatDir(target);
        setDeltaMovement(dir.x * 1.1, 0.8, dir.z * 1.1);
        hurtMarked = true;
        Fx.play(FxType.LEAP).src(this).rgb(kind.color).send(this);
        sound(ModSounds.DASH, 1.0f);
        cooldown = 45;
        return true;
    }

    private void deku(ServerLevel sl, LivingEntity t, double d) {
        if (leapAt(sl, t, d)) return;
        Vec3 dir = flatDir(t);
        Vec3 impact = t.getBoundingBox().getCenter();
        Fx.play(FxType.SMASH).src(this).a(impact).b(dir).rgb(kind.color).f(1.0f).send(sl, impact);
        for (LivingEntity e : enemiesNear(impact, 4.0)) strike(e, 10.0f, dir, 1.7, 0.45);
        sound(ModSounds.HEAVYPUNCH, 1.0f);
        cooldown = 40;
    }

    private void bakugo(ServerLevel sl, LivingEntity t, double d) {
        Vec3 at = t.getBoundingBox().getCenter();
        Fx.play(FxType.PALM_CRACKLE).src(this).n(3).send(this);
        Fx.play(FxType.MHA_EXPLOSION).a(at).f(2.5f).rgb(0xFF8C1A).send(sl, at);
        for (LivingEntity e : enemiesNear(at, 2.5)) {
            Vec3 away = e.position().subtract(at);
            strike(e, 9.0f, away.lengthSqr() < 1e-4 ? new Vec3(0, 0, 1) : away.normalize(), 1.0, 0.5);
        }
        sl.playSound(null, getX(), getY(), getZ(), SoundEvents.FIRECHARGE_USE, SoundSource.NEUTRAL, 1.2f, 0.7f);
        if (combo++ % 3 == 2 && d > 5) {
            Vec3 dir = flatDir(t);
            Fx.play(FxType.BLAST_JET).src(this).b(dir).n(7).send(this);
            setDeltaMovement(dir.x * 1.6, 0.3, dir.z * 1.6);
            hurtMarked = true;
        }
        cooldown = 35;
    }

    private void todoroki(ServerLevel sl, LivingEntity t) {
        if (!novaUsed && getHealth() < getMaxHealth() * 0.5f) {
            novaUsed = true;
            Fx.play(FxType.DUAL_NOVA).a(position()).f(8f).send(sl, position());
            for (LivingEntity e : enemiesNear(position(), 8.0)) {
                Vec3 away = e.position().subtract(position());
                strike(e, 10.0f, away.lengthSqr() < 1e-4 ? new Vec3(0, 0, 1) : away.normalize(), 1.2, 0.4);
                e.setRemainingFireTicks(100);
                e.setTicksFrozen(200);
            }
            sound(ModSounds.ICE2, 1.0f);
            cooldown = 60;
            return;
        }
        Vec3 dir = flatDir(t);
        boolean fire = combo++ % 2 == 0;
        if (fire) {
            Fx.play(FxType.FLAME_JET).src(this).a(getEyePosition()).b(dir).f(7f).rgb(0xFF5A1F).m(0).send(this);
            sound(ModSounds.FIRE, 1.0f);
        } else {
            Fx.play(FxType.ICE_WAVE).a(position()).b(dir).f(7f).rgb(0x9FE8FF).send(this);
            sound(ModSounds.ICE, 1.0f);
        }
        for (LivingEntity e : enemiesNear(position(), 7.5)) {
            Vec3 to = e.position().subtract(position());
            if (to.lengthSqr() > 1e-4 && to.normalize().dot(dir) < 0.6) continue;
            if (fire) {
                strike(e, 6.0f, dir, 0.6, 0.2);
                e.setRemainingFireTicks(100);
            } else {
                strike(e, 5.0f, dir, 0.4, 0.1);
                e.setTicksFrozen(200);
                e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 100, 2));
            }
        }
        cooldown = 40;
    }

    private void ochaco(ServerLevel sl, LivingEntity t) {
        Vec3 at = t.position();
        List<LivingEntity> victims = enemiesNear(at, 4.0);
        for (LivingEntity e : victims) e.addEffect(new MobEffectInstance(MobEffects.LEVITATION, 80, 0));
        Fx.play(FxType.GRAVITY_FIELD).a(at.add(0, 1, 0)).f(4f).rgb(0xFFB6C1).targets(victims).send(sl, at);
        if (getHealth() < getMaxHealth() * 0.5f) {
            Fx.play(FxType.METEORS).a(at).f(6f).rgb(0xFFB6C1).send(sl, at);
            for (LivingEntity e : enemiesNear(at, 6.0)) e.hurt(damageSources().mobAttack(this), 5.0f);
        }
        sound(ModSounds.EFFECT, 1.0f);
        cooldown = 80;
    }

    private void allMight(ServerLevel sl, LivingEntity t, double d) {
        if (leapAt(sl, t, d)) return;
        Vec3 dir = flatDir(t);
        Vec3 impact = t.getBoundingBox().getCenter();
        boolean ult = getHealth() < getMaxHealth() * 0.4f && combo++ % 3 == 2;
        double radius = ult ? 9.0 : 5.0;
        float damage = ult ? 24.0f : 15.0f;
        Fx.play(FxType.SMASH).src(this).a(impact).b(dir).rgb(0xFFD700).f(ult ? 2.2f : 1.6f).send(sl, impact);
        Fx.play(FxType.SHARDS).a(impact).f(1.5f).rgb(0xFFD700).send(sl, impact);
        if (ult) Fx.play(FxType.RING_BURST).a(position()).f(9f).rgb(0xFFD700).n(10).send(sl, position());
        for (LivingEntity e : enemiesNear(impact, radius)) strike(e, damage, dir, 2.0, 0.6);
        sound(ModSounds.HEAVYPUNCH, 0.8f);
        cooldown = ult ? 90 : 50;
    }
}
