package tools.typed;

import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import java.util.Map;

public final class DensityParametersTest {
    public static final class Leaf {
        public float sampleValue(SamplerContext context, int x, int y, int z) {
            return consume(x, z) + y;
        }

        private static float consume(long x, long z) {
            return (float) ((x - z) % 65521);
        }
    }

    public static final class Root {
        public int field;
        public long wideField;
        private final Leaf leaf = new Leaf();
        private final int[] values = {7, 11, 13, 17};

        public float sampleValue(SamplerContext context, int x, int y, int z) {
            int local = x;
            field = z;
            wideField = x;
            return leaf.sampleValue(context, x, y, z)
                    + (x >= 0 && x < values.length ? values[x] : values[x & 3]) + (x < y ? 19 : 23) + ((local + y) & 31);
        }
    }

    public static final class ReusedSlot {
        public float sampleValue(SamplerContext context, int x, int y, int z) {
            x++;
            return x;
        }
    }

    @FunctionalInterface public interface Sampler {
        float sample(SamplerContext context, int x, int y, int z);
    }

    public static final class HandleCaller {
        public static Sampler bind(Root root) {
            return root::sampleValue;
        }
    }

    private static float reference(long x, int y, long z) {
        int[] values = {7, 11, 13, 17};
        return (float) ((x - z) % 65521) + y
                + values[(int) x >= 0 && (int) x < values.length ? (int) x : (int) x & 3] + ((int) x < y ? 19 : 23) + (((int) x + y) & 31);
    }

    public static void main(String[] args) throws Exception {
        Map<String, byte[]> input = Map.of(internal(Root.class), bytes(Root.class),
                internal(Leaf.class), bytes(Leaf.class), internal(HandleCaller.class), bytes(HandleCaller.class));
        var result = DensityParameters.transform(input, DensityParametersTest.class.getClassLoader());
        if (result.succeeded() != 2 || result.failedClasses() != 0) throw new AssertionError(result);
        String rejectedClass = internal(ReusedSlot.class);
        var rejected = DensityParameters.transform(Map.of(rejectedClass, bytes(ReusedSlot.class)),
                DensityParametersTest.class.getClassLoader());
        if (rejected.rejected() != 1 || rejected.failedClasses() != 1 || !rejected.classes().isEmpty()) {
            throw new AssertionError(rejected);
        }
        var loader = new ClassLoader(DensityParametersTest.class.getClassLoader()) {
            @Override protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
                String key = name.replace('.', '/');
                byte[] bytes = result.classes().getOrDefault(key, input.get(key));
                if (bytes == null) return super.loadClass(name, resolve);
                Class<?> type = findLoadedClass(name);
                if (type == null) type = defineClass(name, bytes, 0, bytes.length);
                if (resolve) resolveClass(type);
                return type;
            }
        };
        var transformed = loader.loadClass(Root.class.getName());
        var root = transformed.getConstructor().newInstance();
        var wide = transformed.getMethod("sampleValue", SamplerContext.class, long.class, int.class, long.class);
        var handleCaller = loader.loadClass(HandleCaller.class.getName());
        Sampler handle = (Sampler) handleCaller.getMethod("bind", transformed).invoke(null, root);
        var context = new SamplerContext();
        var original = new Root();
        for (int x : new int[]{Integer.MIN_VALUE, -1024, 0, 1024, Integer.MAX_VALUE}) {
            float expected = original.sampleValue(context, x, 13, -x);
            equal(expected, (float) wide.invoke(root, context, (long) x, 13, (long) -x));
            equal(expected, handle.sample(context, x, 13, -x));
        }
        long x = 3_000_000_000L;
        long z = -3_000_000_001L;
        float expected = reference(x, 13, z);
        float narrowed = original.sampleValue(context, (int) x, 13, (int) z);
        if (Float.floatToRawIntBits(expected) == Float.floatToRawIntBits(narrowed)) {
            throw new AssertionError("fixture must distinguish wide coordinates");
        }
        equal(expected, (float) wide.invoke(root, context, x, 13, z));
        if (transformed.getField("field").getInt(root) != (int) z
                || transformed.getField("wideField").getLong(root) != x) throw new AssertionError("field stores");
        System.out.println("DensityParametersTest passed");
    }

    private static void equal(float expected, float actual) {
        if (Float.floatToRawIntBits(expected) != Float.floatToRawIntBits(actual)) {
            throw new AssertionError("expected " + expected + ", got " + actual);
        }
    }

    private static String internal(Class<?> type) {
        return type.getName().replace('.', '/');
    }

    private static byte[] bytes(Class<?> type) throws Exception {
        try (var in = type.getResourceAsStream("/" + internal(type) + ".class")) {
            return in.readAllBytes();
        }
    }
}