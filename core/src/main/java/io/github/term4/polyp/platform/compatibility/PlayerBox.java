package io.github.term4.polyp.platform.compatibility;

/** A player's standing box and eye. */
public record PlayerBox(double width, double height, double eye) {

    /** 1.8's and modern's alike. */
    public static final PlayerBox STANDARD = new PlayerBox(0.6, 1.8, 1.62);

    public PlayerBox {
        if (!(width > 0 && height > 0 && eye >= 0)) throw new IllegalArgumentException("bad player box " + width + "x" + height + " eye " + eye);
    }

    public boolean standard() { return equals(STANDARD); }
}
