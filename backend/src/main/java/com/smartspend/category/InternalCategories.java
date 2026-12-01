package com.smartspend.category;

import java.util.Set;

/**
 * Categorías del sistema reservadas para movimientos técnicos (traspasos, efectivo, ajustes).
 * No se muestran en los desplegables ni se pueden presupuestar.
 */
public final class InternalCategories {

    public static final String TRANSFER_OUT = "Traspaso (Salida)";
    public static final String TRANSFER_IN = "Traspaso (Entrada)";
    public static final String CASH = "Efectivo";
    public static final String ADJUSTMENT = "Ajuste de saldo";

    public static final Set<String> NAMES = Set.of(TRANSFER_OUT, TRANSFER_IN, CASH, ADJUSTMENT);

    private InternalCategories() {}

    public static boolean isInternal(Category category) {
        return category != null && Boolean.TRUE.equals(category.getIsDefault()) && NAMES.contains(category.getName());
    }
}
