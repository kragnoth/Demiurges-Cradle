package com.example.thaumaturgesolver.client;

/**
 * Geometry of Thaumaturge's research table GUI, in coordinates relative to the GUI's top-left corner.
 *
 * <p>These mirror private constants in {@code ResearchTableScreen} (HEX_ORIGIN_X/Y, HEX_SIZE, SHEET_*), which
 * addons cannot read. If Thaumaturge ever moves the sheet, change them here and nowhere else.
 */
final class TableLayout {
    static final int GUI_SIZE = 255;
    static final int SHEET_X = 94;
    static final int SHEET_Y = 8;
    static final int SHEET_SIZE = 150;
    static final int HEX_ORIGIN_X = 169;
    static final int HEX_ORIGIN_Y = 83;
    static final float HEX_SIZE = 9.0F;
    static final int ICON = 16;

    private TableLayout() {}
}
