package io.github.viimeinen1.ainventory.Interfaces;

/**
 * Condition of a dynamic slot.
 */
@FunctionalInterface
public interface DynamicCondition {
    /**
     * Run dynamic slot condition
     * @return true if the slot builder of this condition should be run
     */
    boolean run();
}
