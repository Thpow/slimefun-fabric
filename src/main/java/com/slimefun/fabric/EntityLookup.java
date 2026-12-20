package com.slimefun.fabric;

import java.util.Locale;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntityType;

/** Safe entity lookup: vanilla's entity registry silently defaults unknown ids to pig. */
public final class EntityLookup {

    private EntityLookup() {}

    public static EntityType<?> byId(String id) {
        if (id == null || id.isBlank()) {
            return null;
        }
        Identifier identifier;
        try {
            identifier = Identifier.parse(id.indexOf(':') >= 0
                    ? id : id.toLowerCase(Locale.ROOT));
        } catch (RuntimeException invalid) {
            return null;
        }
        return byId(identifier);
    }

    public static EntityType<?> byId(Identifier identifier) {
        if (identifier == null || !BuiltInRegistries.ENTITY_TYPE.containsKey(identifier)) {
            return null;
        }
        return BuiltInRegistries.ENTITY_TYPE.getValue(identifier);
    }
}
