package tools.typed;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Lists classes that declare a sampler method with int X/Z, i.e. the set that a
 * parameter-widening migration would have to rewrite one by one.
 *
 * <p>Usage: CountSamplers game.jar</p>
 */
public final class CountSamplers {

    public static void main(String[] args) throws Exception {
        List<String> hits = new ArrayList<>();
        try (ZipFile zip = new ZipFile(args[0])) {
            Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                if (!entry.getName().endsWith(".class")) {
                    continue;
                }
                String name = entry.getName().substring(0, entry.getName().length() - 6);
                try (InputStream in = zip.getInputStream(entry)) {
                    new ClassReader(in).accept(new ClassVisitor(Opcodes.ASM9) {
                        @Override
                        public MethodVisitor visitMethod(int access, String mName, String desc, String sig, String[] ex) {
                            if (mName.equals("sampleValue") || mName.equals("sampleVolume")) {
                                if (desc.contains("SamplerContext;III") || desc.endsWith("DensityVolume;)V")) {
                                    hits.add(name + "." + mName + desc);
                                }
                            }
                            return null;
                        }
                    }, 0);
                }
            }
        }
        hits.forEach(System.out::println);
        System.out.println("TOTAL " + hits.size());
    }
}
