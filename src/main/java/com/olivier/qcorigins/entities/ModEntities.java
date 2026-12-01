package com.olivier.qcorigins.entities;

import com.olivier.qcorigins.QuoicouOrigins;
import com.olivier.qcorigins.grapple.TongueGrappleEntity;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricEntityTypeBuilder;
import net.minecraft.entity.EntityDimensions;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;

public class ModEntities {

    public static final EntityType<TongueGrappleEntity> GRAPPLE_HOOK = Registry.register(
        Registries.ENTITY_TYPE, QuoicouOrigins.id("grapple_hook"),
        FabricEntityTypeBuilder.<TongueGrappleEntity>create(SpawnGroup.MISC, TongueGrappleEntity::new)
            .dimensions(EntityDimensions.fixed(0.25f, 0.25f))
            .trackRangeBlocks(64)
            .trackedUpdateRate(1)
            .disableSummon()
            .build());

    public static void initialize() { }   // force le chargement de la classe
}