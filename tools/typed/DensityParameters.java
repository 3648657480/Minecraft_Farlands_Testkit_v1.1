package tools.typed;

import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;
import org.objectweb.asm.tree.analysis.*;

import java.nio.file.Path;
import java.util.*;
import java.util.zip.ZipFile;

import static org.objectweb.asm.Opcodes.*;

/** Offline migration of the density sampler coordinate parameters. */
final class DensityParameters {
    private static final String PACKAGE = "net/minecraft/world/level/levelgen/densityfunction/";
    private static final String CONTEXT = "L" + PACKAGE + "SamplerContext;";
    private static final String BOUND = PACKAGE + "DensitySampler$Bound";

    record Key(String owner, String name, String descriptor) {}
    record Result(Map<String, byte[]> classes, int succeeded, int rejected, int failedClasses) {}

    static Result transform(Map<String, byte[]> input, ClassLoader loader) {
        Map<String, ClassNode> nodes = new LinkedHashMap<>();
        Set<Key> targets = new HashSet<>();
        input.forEach((name, bytes) -> {
            ClassNode node = new ClassNode();
            new ClassReader(bytes).accept(node, 0);
            nodes.put(name, node);
            for (MethodNode method : node.methods) {
                if ((method.name.equals("sampleValue") || method.name.equals("sampleVolume"))
                        && (method.desc.equals("(" + CONTEXT + "III)F")
                        || method.desc.equals("(" + CONTEXT + "III)V")
                        || method.desc.equals("(III)F") && method.name.equals("sampleValue")
                        && bound(name, input, new HashSet<>()))) {
                    targets.add(new Key(name, method.name, method.desc));
                }
            }
        });

        Map<String, byte[]> output = new LinkedHashMap<>();
        int succeeded = 0;
        int rejected = 0;
        int failedClasses = 0;
        for (ClassNode node : nodes.values()) {
            List<MethodNode> methods = node.methods.stream()
                    .filter(m -> targets.contains(new Key(node.name, m.name, m.desc))).toList();
            if (methods.isEmpty()) continue;
            int implementations = (int) methods.stream()
                    .filter(m -> m.name.equals("sampleValue") && (m.access & ACC_ABSTRACT) == 0).count();
            MethodNode current = null;
            try {
                for (MethodNode method : methods) {
                    current = method;
                    String descriptor = widened(method.desc);
                    if (node.methods.stream().anyMatch(m -> m.name.equals(method.name) && m.desc.equals(descriptor))) {
                        throw new AnalyzerException(null, "widened descriptor already exists");
                    }
                    MethodNode bridge = bridge(node, method, descriptor);
                    if ((method.access & ACC_NATIVE) != 0) {
                        throw new AnalyzerException(null, "native sampler");
                    }
                    if ((method.access & ACC_ABSTRACT) == 0) {
                        rewrite(node.name, method, nodes, targets);
                    }
                    method.desc = descriptor;
                    method.signature = null;
                    node.methods.add(bridge);
                }
                ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES | ClassWriter.COMPUTE_MAXS) {
                    @Override protected ClassLoader getClassLoader() { return loader; }
                };
                node.accept(writer);
                output.put(node.name, writer.toByteArray());
                succeeded += implementations;
            } catch (AnalyzerException | RuntimeException | LinkageError failure) {
                int index = failure instanceof AnalyzerException error && error.node != null
                        ? current.instructions.indexOf(error.node) : -1;
                System.err.printf("%s.%s%s instruction %d: %s%n",
                        node.name, current.name, current.desc, index, failure.getMessage());
                rejected += implementations;
                failedClasses++;
            }
        }
        return new Result(output, succeeded, rejected, failedClasses);
    }

    private static boolean bound(String name, Map<String, byte[]> input, Set<String> visited) {
        if (BOUND.equals(name)) return true;
        if (!visited.add(name) || !input.containsKey(name)) return false;
        ClassReader reader = new ClassReader(input.get(name));
        if (bound(reader.getSuperName(), input, visited)) return true;
        for (String parent : reader.getInterfaces()) {
            if (bound(parent, input, visited)) return true;
        }
        return false;
    }

    private static String widened(String descriptor) {
        return descriptor.replace("III)", "JIJ)");
    }

    private static MethodNode bridge(ClassNode owner, MethodNode method, String descriptor) {
        int access = method.access;
        MethodNode bridge = new MethodNode((access & ~(ACC_ABSTRACT | ACC_NATIVE | ACC_SYNCHRONIZED))
                | ACC_BRIDGE | ACC_SYNTHETIC, method.name, method.desc, method.signature,
                method.exceptions.toArray(String[]::new));
        boolean isStatic = (access & ACC_STATIC) != 0;
        boolean isInterface = (owner.access & ACC_INTERFACE) != 0;
        int slot = 0;
        if (!isStatic) bridge.visitVarInsn(ALOAD, slot++);
        Type[] args = Type.getArgumentTypes(method.desc);
        for (int i = 0; i < args.length; i++) {
            bridge.visitVarInsn(args[i].getOpcode(ILOAD), slot++);
            if (i == args.length - 3 || i == args.length - 1) bridge.visitInsn(I2L);
        }
        int opcode = isStatic ? INVOKESTATIC : (access & ACC_PRIVATE) != 0 ? INVOKESPECIAL
                : isInterface ? INVOKEINTERFACE : INVOKEVIRTUAL;
        bridge.visitMethodInsn(opcode, owner.name, method.name, descriptor, isInterface);
        bridge.visitInsn(Type.getReturnType(descriptor).getOpcode(IRETURN));
        return bridge;
    }

    private static boolean target(Key key, Map<String, ClassNode> nodes, Set<Key> targets) {
        if (targets.contains(key)) return true;
        ClassNode owner = nodes.get(key.owner());
        if (owner == null || owner.methods.stream().anyMatch(m ->
                m.name.equals(key.name()) && m.desc.equals(key.descriptor()))) return false;
        if (target(new Key(owner.superName, key.name(), key.descriptor()), nodes, targets)) return true;
        for (String parent : owner.interfaces) {
            if (target(new Key(parent, key.name(), key.descriptor()), nodes, targets)) return true;
        }
        return false;
    }

    private static void rewrite(String owner, MethodNode method, Map<String, ClassNode> nodes,
                                Set<Key> targets) throws AnalyzerException {
        int x = ((method.access & ACC_STATIC) == 0 ? 1 : 0)
                + Type.getArgumentTypes(method.desc).length - 3;
        int z = x + 2;
        AbstractInsnNode[] instructions = method.instructions.toArray();
        Set<AbstractInsnNode> loads = new HashSet<>();
        for (AbstractInsnNode insn : instructions) {
            if (insn instanceof VarInsnNode var && (var.var == x || var.var == z)) {
                if (var.getOpcode() != ILOAD) throw new AnalyzerException(insn, "coordinate slot reused");
                loads.add(insn);
            }
            if (insn instanceof IincInsnNode increment && (increment.var == x || increment.var == z)) {
                throw new AnalyzerException(insn, "coordinate slot incremented");
            }
        }
        var sources = new Analyzer<>(new SourceInterpreter()).analyze(owner, method);
        var types = new Analyzer<>(new BasicVerifier()).analyze(owner, method);
        OperandReader reader = new OperandReader();
        int scratch = method.maxLocals + 2;
        int maxLocals = scratch;
        for (int i = 0; i < instructions.length; i++) {
            AbstractInsnNode insn = instructions[i];
            int opcode = insn.getOpcode();
            if (opcode < 0) continue;
            boolean forward = insn instanceof MethodInsnNode call
                    && target(new Key(call.owner, call.name, call.desc), nodes, targets);
            if (sources[i] == null) {
                if (loads.contains(insn)) throw new AnalyzerException(insn, "unreachable coordinate load");
                continue;
            }
            reader.count = 0;
            new Frame<>(types[i]).execute(insn, reader);
            int size = sources[i].getStackSize();
            if (opcode >= POP && opcode <= SWAP) {
                // The JVM stack permutations are sensitive to category-1 versus category-2 values.
                int depth = switch (opcode) {
                    case POP, DUP -> 1;
                    case POP2, DUP_X1, DUP2, SWAP -> 2;
                    case DUP_X2, DUP2_X1 -> 3;
                    default -> 4;
                };
                for (int j = Math.max(0, size - depth); j < size; j++) {
                    if (wide(sources[i].getStack(j), loads, insn)) {
                        throw new AnalyzerException(insn, "stack operation on a widened coordinate");
                    }
                }
                continue;
            }
            int[] conversions = new int[reader.count];
            int first = reader.count;
            for (int j = 0; j < reader.count; j++) {
                int stack = size - reader.count + j;
                boolean wide = wide(sources[i].getStack(stack), loads, insn);
                boolean expectsWide = forward && (j == reader.count - 3 || j == reader.count - 1);
                if (wide && (opcode == I2L || opcode == I2D || opcode == I2F)) {
                    if (opcode == I2L) method.instructions.remove(insn);
                    else method.instructions.set(insn, new InsnNode(opcode == I2D ? L2D : L2F));
                    break;
                }
                if (wide != expectsWide) {
                    if (!BasicValue.INT_VALUE.equals(types[i].getStack(stack))) {
                        throw new AnalyzerException(insn, "coordinate operand is not an int in the original frame");
                    }
                    conversions[j] = wide ? L2I : I2L;
                    first = Math.min(first, j);
                }
            }
            if (first < reader.count) {
                InsnList patch = new InsnList();
                int[] slots = new int[reader.count];
                Type[] spill = new Type[reader.count];
                int next = scratch;
                for (int j = reader.count - 1; j > first; j--) {
                    int stack = size - reader.count + j;
                    Type type = wide(sources[i].getStack(stack), loads, insn)
                            ? Type.LONG_TYPE : types[i].getStack(stack).getType();
                    if (type == null) throw new AnalyzerException(insn, "unknown spill type");
                    slots[j] = next;
                    spill[j] = type;
                    next += type.getSize();
                    patch.add(new VarInsnNode(type.getOpcode(ISTORE), slots[j]));
                }
                maxLocals = Math.max(maxLocals, next);
                for (int j = first; j < reader.count; j++) {
                    if (j > first) patch.add(new VarInsnNode(spill[j].getOpcode(ILOAD), slots[j]));
                    if (conversions[j] != 0) patch.add(new InsnNode(conversions[j]));
                }
                method.instructions.insertBefore(insn, patch);
            }
            if (forward) ((MethodInsnNode) insn).desc = widened(((MethodInsnNode) insn).desc);
        }
        for (AbstractInsnNode insn : instructions) {
            if (insn instanceof VarInsnNode var) {
                var.var = slot(var.var, x, z);
                if (loads.contains(insn)) var.setOpcode(LLOAD);
            } else if (insn instanceof IincInsnNode increment) {
                increment.var = slot(increment.var, x, z);
            }
        }
        // Debug locals may describe reused slots and old parameter types.
        method.localVariables = null;
        method.visibleLocalVariableAnnotations = null;
        method.invisibleLocalVariableAnnotations = null;
        method.maxLocals = maxLocals;
        String old = method.desc;
        method.desc = widened(old);
        try {
            new Analyzer<>(new BasicVerifier()).analyzeAndComputeMaxs(owner, method);
        } finally {
            method.desc = old;
        }
    }

    private static int slot(int old, int x, int z) {
        return old + (old > x ? 1 : 0) + (old > z ? 1 : 0);
    }

    private static boolean wide(SourceValue value, Set<AbstractInsnNode> loads, AbstractInsnNode use)
            throws AnalyzerException {
        boolean wide = value.insns.stream().anyMatch(loads::contains);
        if (wide && !value.insns.stream().allMatch(loads::contains)) {
            throw new AnalyzerException(use, "merged int and widened coordinate");
        }
        return wide;
    }

    /** Let ASM's verifier and Frame.execute enumerate each instruction's consumed operands. */
    private static final class OperandReader extends BasicVerifier {
        int count;
        OperandReader() { super(ASM9); }
        @Override public BasicValue copyOperation(AbstractInsnNode insn, BasicValue value)
                throws AnalyzerException {
            if (insn.getOpcode() >= ISTORE && insn.getOpcode() <= ASTORE) count = 1;
            return super.copyOperation(insn, value);
        }
        @Override public BasicValue unaryOperation(AbstractInsnNode insn, BasicValue value)
                throws AnalyzerException {
            count = 1;
            return super.unaryOperation(insn, value);
        }
        @Override public BasicValue binaryOperation(AbstractInsnNode insn, BasicValue a, BasicValue b)
                throws AnalyzerException {
            count = 2;
            return super.binaryOperation(insn, a, b);
        }
        @Override public BasicValue ternaryOperation(AbstractInsnNode insn, BasicValue a, BasicValue b, BasicValue c)
                throws AnalyzerException {
            count = 3;
            return super.ternaryOperation(insn, a, b, c);
        }
        @Override public BasicValue naryOperation(AbstractInsnNode insn, List<? extends BasicValue> values)
                throws AnalyzerException {
            count = values.size();
            return super.naryOperation(insn, values);
        }
    }

    public static void main(String[] args) throws Exception {
        Path jar = Path.of(args[0]);
        Map<String, byte[]> classes = new LinkedHashMap<>();
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            for (var entry : Collections.list(zip.entries())) {
                if (!entry.getName().endsWith(".class")) continue;
                try (var in = zip.getInputStream(entry)) {
                    classes.put(entry.getName().substring(0, entry.getName().length() - 6), in.readAllBytes());
                }
            }
        }
        try (var loader = new java.net.URLClassLoader(new java.net.URL[]{jar.toUri().toURL()},
                DensityParameters.class.getClassLoader())) {
            Result result = transform(classes, loader);
            System.out.printf("sampleValue transformed=%d rejected=%d%n", result.succeeded(), result.rejected());
            if (result.failedClasses() != 0) System.exit(1);
        }
    }
}