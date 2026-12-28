package io.github.term4.polyp.util.weather;

/** Vanilla's fixed-seed biome noises ({@code Biome.TEMPERATURE_NOISE} and kin), bit-exact to 26.4.1. */
final class ClimateNoise {

    private ClimateNoise() {}

    static final Simplex TEMPERATURE = new Simplex(new Lcg(1234L));
    static final Simplex BIOME_INFO = new Simplex(new Lcg(2345L));
    private static final Simplex[] FROZEN;
    private static final double[] FROZEN_FREQUENCY = {1.0, 0.5, 0.25};
    private static final float[] FROZEN_AMPLITUDE = {0.14285715F, 0.2857143F, 0.5714286F};

    static {
        Lcg random = new Lcg(3456L);
        FROZEN = new Simplex[]{new Simplex(random), new Simplex(random), new Simplex(random)};
    }

    static float frozen(double x, double z) {
        float value = 0.0F;
        for (int i = 0; i < FROZEN.length; i++) {
            double f = FROZEN_FREQUENCY[i];
            value += FROZEN_AMPLITUDE[i] * FROZEN[i].get(x * f, z * f);
        }
        return value;
    }

    // LegacyRandomSource through BitRandomSource: nextDouble scales by a FLOAT constant
    static final class Lcg {
        private long seed;

        Lcg(long seed) { this.seed = (seed ^ 25214903917L) & 281474976710655L; }

        int next(int bits) {
            seed = seed * 25214903917L + 11L & 281474976710655L;
            return (int) (seed >> 48 - bits);
        }

        double nextDouble() {
            int upper = next(26);
            int lower = next(27);
            return (((long) upper << 27) + lower) * 1.110223E-16F;
        }

        int nextInt(int bound) {
            if ((bound & bound - 1) == 0) return (int) ((long) bound * next(31) >> 31);
            int sample, modulo;
            do {
                sample = next(31);
                modulo = sample % bound;
            } while (sample - modulo + (bound - 1) < 0);
            return modulo;
        }
    }

    // SimplexNoise(random, discardNoiseOffset = true): offsets drawn and dropped
    static final class Simplex {
        private static final int[][] GRADIENT = {
                {1, 1, 0}, {-1, 1, 0}, {1, -1, 0}, {-1, -1, 0}, {1, 0, 1}, {-1, 0, 1}, {1, 0, -1}, {-1, 0, -1},
                {0, 1, 1}, {0, -1, 1}, {0, 1, -1}, {0, -1, -1}};
        private static final double SQRT_3 = Math.sqrt(3.0);
        private static final double F2 = 0.5 * (SQRT_3 - 1.0);
        private static final double G2 = (3.0 - SQRT_3) / 6.0;
        private final byte[] perms = new byte[256];

        Simplex(Lcg random) {
            random.nextDouble();
            random.nextDouble();
            random.nextDouble();
            for (int i = 0; i < 256; i++) perms[i] = (byte) i;
            for (int i = 0; i < 256; i++) {
                int offset = random.nextInt(256 - i);
                byte tmp = perms[i];
                perms[i] = perms[offset + i];
                perms[offset + i] = tmp;
            }
        }

        private int permute(int x) { return perms[x & 0xFF] & 0xFF; }

        private static double corner(int index, double x, double y) {
            double t = 0.5 - x * x - y * y;
            if (t < 0.0) return 0.0;
            t *= t;
            return t * t * (GRADIENT[index][0] * x + GRADIENT[index][1] * y);
        }

        float get(double xin, double yin) {
            double s = (xin + yin) * F2;
            int i = (int) Math.floor(xin + s);
            int j = (int) Math.floor(yin + s);
            double t = (i + j) * G2;
            double x0 = xin - (i - t);
            double y0 = yin - (j - t);
            int i1 = x0 > y0 ? 1 : 0;
            int j1 = 1 - i1;
            double x1 = x0 - i1 + G2;
            double y1 = y0 - j1 + G2;
            double x2 = x0 - 1.0 + 2.0 * G2;
            double y2 = y0 - 1.0 + 2.0 * G2;
            int ii = i & 0xFF;
            int jj = j & 0xFF;
            int gi0 = permute(ii + permute(jj)) % 12;
            int gi1 = permute(ii + i1 + permute(jj + j1)) % 12;
            int gi2 = permute(ii + 1 + permute(jj + 1)) % 12;
            return (float) (70.0 * (corner(gi0, x0, y0) + corner(gi1, x1, y1) + corner(gi2, x2, y2)));
        }
    }
}
