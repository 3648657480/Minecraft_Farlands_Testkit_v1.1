import java.math.BigInteger;
import java.util.Locale;

public final class ColumnSpike {
    private static final int SEED = 1729;
    private static final int FIRST_Z = -21;
    private static final int COLUMN_COUNT = 8;
    private static final int MIN_Y = -64;
    private static final int MAX_Y = 320;
    private static final int SAMPLE_COUNT = MAX_Y - MIN_Y + 1;
    private static final int CHUNK_COLUMNS = 16 * 16;

    public static void main(String[] args) {
        if (args.length != 1 || !args[0].matches("[+-]?[0-9]+")) {
            System.err.println("Usage: java ColumnSpike <decimal-x>");
            System.exit(2);
        }

        BigInteger x = new BigInteger(args[0]);
        System.out.printf(Locale.ROOT, "precision-spike-v1 seed=%d x=%s y=%d..%d z=%d..%d%n",
                SEED, x, MIN_Y, MAX_Y, FIRST_Z, FIRST_Z + COLUMN_COUNT - 1);
        System.out.flush();

        LatticeNoise noise = new LatticeNoise();
        Column[] warmup = new Column[COLUMN_COUNT];
        for (int i = 0; i < COLUMN_COUNT; i++) {
            warmup[i] = scan(noise, x, BigInteger.valueOf(FIRST_Z + i));
        }

        Column[] columns = new Column[COLUMN_COUNT];
        long[] elapsed = new long[COLUMN_COUNT];
        for (int i = 0; i < COLUMN_COUNT; i++) {
            BigInteger z = BigInteger.valueOf(FIRST_Z + i);
            long start = System.nanoTime();
            columns[i] = scan(noise, x, z);
            elapsed[i] = System.nanoTime() - start;
            if (columns[i].surfaceY != warmup[i].surfaceY) {
                throw new IllegalStateException("Surface changed after warmup at z=" + z);
            }
        }

        long totalNanos = 0;
        for (int i = 0; i < COLUMN_COUNT; i++) {
            int z = FIRST_Z + i;
            Column column = columns[i];
            System.out.printf(Locale.ROOT, "z=%d surfaceY=%d%n", z, column.surfaceY);
            for (int j = 0; j < SAMPLE_COUNT; j++) {
                System.out.println("y=" + (MIN_Y + j) + " density=" + Double.toHexString(column.densities[j]));
            }
            System.err.printf(Locale.ROOT, "z=%d columnMs=%.6f%n", z, elapsed[i] / 1_000_000.0);
            totalNanos += elapsed[i];
        }
        double meanColumnMs = totalNanos / (COLUMN_COUNT * 1_000_000.0);
        System.err.printf(Locale.ROOT, "meanColumnMs=%.6f meanSampleMs=%.9f estimatedChunkMs=%.6f%n",
                meanColumnMs, meanColumnMs / SAMPLE_COUNT, meanColumnMs * CHUNK_COLUMNS);
    }

    private static Column scan(LatticeNoise noise, BigInteger x, BigInteger z) {
        double[] densities = new double[SAMPLE_COUNT];
        int surfaceY = MIN_Y - 1;
        for (int y = MIN_Y; y <= MAX_Y; y++) {
            double density = 96.0 - y + noise.sample(x, BigInteger.valueOf(y), z, SEED);
            densities[y - MIN_Y] = density;
            if (density >= 0.0) {
                surfaceY = y;
            }
        }
        return new Column(surfaceY, densities);
    }

    private record Column(int surfaceY, double[] densities) {}
}
