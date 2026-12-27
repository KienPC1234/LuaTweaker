package com.luatweaker.common.entity.ai;

import com.luatweaker.api.entity.IEntity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Target-class names must resolve to the right vanilla entity classes. */
class MobGoalHelperTargetClassTest {

    static IEntity mockEntity() {
        return new IEntity() {
            @Override public String getType() { return "test:mob"; }
            @Override public String getName() { return "mob"; }
            @Override public float getHealth() { return 10.0f; }
            @Override public void setHealth(float health) { }
            @Override public float getMaxHealth() { return 10.0f; }
            @Override public boolean isAlive() { return true; }
            @Override public void remove() { }
            @Override public Object getRawEntity() { return null; }
        };
    }

    @Test
    void playerNameResolvesToPlayer() {
        assertEquals(Player.class,
                MobGoalHelper.resolveTargetClass("player", mockEntity()),
                "the player target name must resolve to the vanilla Player class");
    }

    @Test
    void monstersNameResolvesToMonster() {
        assertEquals(Monster.class,
                MobGoalHelper.resolveTargetClass("MONSTERS", mockEntity()),
                "the case-insensitive monsters name must resolve to the vanilla Monster class");
    }

    @Test
    void animalNameResolvesToAnimal() {
        assertEquals(Animal.class,
                MobGoalHelper.resolveTargetClass("animal", mockEntity()),
                "the animal target name must resolve to the vanilla Animal class");
    }

    @Test
    void villagerNameResolvesToVillager() {
        assertEquals(AbstractVillager.class,
                MobGoalHelper.resolveTargetClass("villager", mockEntity()),
                "the villager target name must resolve to the vanilla villager class");
    }

    @Test
    void golemNameResolvesToIronGolem() {
        assertEquals(IronGolem.class,
                MobGoalHelper.resolveTargetClass("golem", mockEntity()),
                "the golem target name must resolve to the vanilla IronGolem class");
    }

    @Test
    void livingNameResolvesToLivingEntity() {
        assertEquals(LivingEntity.class,
                MobGoalHelper.resolveTargetClass("living", mockEntity()),
                "the living target name must resolve to the vanilla LivingEntity class");
    }
}
