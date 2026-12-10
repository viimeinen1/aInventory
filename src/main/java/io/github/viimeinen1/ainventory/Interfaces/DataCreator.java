package io.github.viimeinen1.ainventory.Interfaces;

import org.bukkit.entity.HumanEntity;
import org.jetbrains.annotations.Nullable;

/**
 * Data creator
 *
 * @param <T> type of the data
 */
@FunctionalInterface
public interface DataCreator<T> {
    /**
     * Run data creator
     * @param player player of the view, null for shared inventories
     * @return data
     */
    T run(@Nullable HumanEntity player);
}
