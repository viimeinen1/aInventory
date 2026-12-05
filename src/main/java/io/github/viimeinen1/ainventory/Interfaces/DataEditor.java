package io.github.viimeinen1.ainventory.Interfaces;

import io.github.viimeinen1.ainventory.View.View;

/**
 * Data editor for opening a view
 */
@FunctionalInterface
public interface DataEditor {
    /**
     * Run data editor
     * @param data data of the view
     */
    void run(View.Data data);
}
