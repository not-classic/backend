package com.notclassic.studio.domain;

/**
 * Règle géométrique de placement (RG-03), implémentée à l'identique côté navigateur (FRONTEND/src/studio/geometry.ts).
 *
 * <p>Repère relatif à la zone : elle mesure 1 × 1, centre en (0, 0).
 * <ul>
 *   <li>À l'échelle 1, le design est « contenu » dans la zone en conservant ses proportions : il touche la zone
 *       sur une dimension. {@code scale} ∈ ]0, 1] réduit cette taille.</li>
 *   <li>{@code offsetX/offsetY} : déplacement du centre du design, en fraction de la zone.</li>
 *   <li>{@code rotation} en degrés, autour du centre du design.</li>
 * </ul>
 * Le design doit rester entier dans la zone : on contrôle la boîte englobante du rectangle tourné, calculée en
 * pixels (la zone n'est pas forcément carrée) puis ramenée au repère relatif.
 */
public final class PlacementBounds {

    static final double EPSILON = 1e-6;

    private PlacementBounds() {
    }

    /**
     * Demi-dimensions relatives de la boîte englobante du design placé.
     *
     * @param designAspect largeur / hauteur du fichier du design
     * @param zoneAspect   largeur / hauteur de la zone, en pixels du mockup
     */
    public static double[] halfExtents(double designAspect, double zoneAspect, double scale, double rotationDegrees) {
        // Taille contenue (relative à la zone) à l'échelle 1
        double w = designAspect >= zoneAspect ? 1 : designAspect / zoneAspect;
        double h = designAspect >= zoneAspect ? zoneAspect / designAspect : 1;
        w *= scale;
        h *= scale;
        double rad = Math.toRadians(rotationDegrees);
        double cos = Math.abs(Math.cos(rad));
        double sin = Math.abs(Math.sin(rad));
        // Boîte englobante en pixels (zone de largeur zoneAspect et de hauteur 1), ramenée au repère relatif
        double halfX = (w * cos + h * sin / zoneAspect) / 2;
        double halfY = (w * zoneAspect * sin + h * cos) / 2;
        return new double[]{halfX, halfY};
    }

    public static boolean fitsInZone(double designAspect, double zoneAspect, double scale,
                                     double offsetX, double offsetY, double rotation) {
        if (!(scale > 0 && scale <= 1) || !(designAspect > 0) || !(zoneAspect > 0)) {
            return false;
        }
        double[] half = halfExtents(designAspect, zoneAspect, scale, rotation);
        return Math.abs(offsetX) + half[0] <= 0.5 + EPSILON && Math.abs(offsetY) + half[1] <= 0.5 + EPSILON;
    }
}
