import java.io.*;
import java.util.*;
import java.util.jar.*;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;

/**
 * Đổi lambda (invokedynamic) trong các .jar thành lớp thường, gộp vào một .jar.
 * Android không có java.lang.invoke.LambdaMetafactory và dalvik-exchange không tự đổi, nên để nguyên thì app văng ngay khi mở.
 * Chạy: java -cp asm.jar:asm-tree.jar tools/Delambda.java ra.jar vao1.jar vao2.jar ...
 */
public class Delambda {
    public static void main(String[] a) throws Exception {
        Map<String, byte[]> out = new TreeMap<>();
        for (int i = 1; i < a.length; i++) try (JarFile j = new JarFile(a[i])) {
            for (JarEntry e : Collections.list(j.entries())) if (e.getName().endsWith(".class")) one(j.getInputStream(e).readAllBytes(), out);
        }
        try (JarOutputStream z = new JarOutputStream(new FileOutputStream(a[0]))) {
            for (Map.Entry<String, byte[]> e : out.entrySet()) {
                JarEntry n = new JarEntry(e.getKey() + ".class"); n.setTime(315532800000L); z.putNextEntry(n); z.write(e.getValue());
            }
        }
    }

    static void one(byte[] in, Map<String, byte[]> out) {
        ClassNode c = new ClassNode();
        new ClassReader(in).accept(c, 0);
        int n = 0;
        for (MethodNode m : new ArrayList<>(c.methods)) for (AbstractInsnNode x : m.instructions.toArray()) {
            if (!(x instanceof InvokeDynamicInsnNode)) continue;
            InvokeDynamicInsnNode d = (InvokeDynamicInsnNode) x;
            if (!d.bsm.getOwner().equals("java/lang/invoke/LambdaMetafactory") || !d.bsm.getName().equals("metafactory"))
                throw new IllegalStateException(c.name + ": " + d.bsm);
            String name = c.name + "$$Lambda" + n++;
            out.put(name, make(c, name, d));
            m.instructions.set(x, new MethodInsnNode(Opcodes.INVOKESTATIC, name, "make", d.desc, false));
        }
        c.innerClasses.removeIf(i -> i.name.startsWith("java/lang/invoke/"));
        ClassWriter w = new ClassWriter(0);
        c.accept(w);
        out.put(c.name, w.toByteArray());
    }

    static byte[] make(ClassNode c, String name, InvokeDynamicInsnNode d) {
        Type[] caps = Type.getArgumentTypes(d.desc);
        String iface = Type.getReturnType(d.desc).getInternalName();
        Type sam = (Type) d.bsmArgs[0], real = (Type) d.bsmArgs[2];
        Handle h = (Handle) d.bsmArgs[1];
        if (h.getTag() == Opcodes.H_NEWINVOKESPECIAL) throw new IllegalStateException("constructor ref");
        // Thân lambda là hàm private của lớp gốc: mở cho lớp mới cùng gói gọi được
        if (h.getOwner().equals(c.name)) for (MethodNode m : c.methods)
            if (m.name.equals(h.getName()) && m.desc.equals(h.getDesc())) m.access &= ~Opcodes.ACC_PRIVATE;
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        w.visit(Opcodes.V1_8, Opcodes.ACC_FINAL | Opcodes.ACC_SUPER | Opcodes.ACC_SYNTHETIC, name, null, "java/lang/Object", new String[]{iface});
        for (int i = 0; i < caps.length; i++) w.visitField(Opcodes.ACC_PRIVATE | Opcodes.ACC_FINAL, "f" + i, caps[i].getDescriptor(), null, null);
        String init = Type.getMethodDescriptor(Type.VOID_TYPE, caps);
        MethodVisitor m = w.visitMethod(0, "<init>", init, null, null);
        m.visitCode();
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        int v = 1;
        for (int i = 0; i < caps.length; i++) {
            m.visitVarInsn(Opcodes.ALOAD, 0);
            m.visitVarInsn(caps[i].getOpcode(Opcodes.ILOAD), v);
            m.visitFieldInsn(Opcodes.PUTFIELD, name, "f" + i, caps[i].getDescriptor());
            v += caps[i].getSize();
        }
        m.visitInsn(Opcodes.RETURN); m.visitMaxs(0, 0); m.visitEnd();

        m = w.visitMethod(Opcodes.ACC_STATIC, "make", d.desc, null, null);
        m.visitCode();
        m.visitTypeInsn(Opcodes.NEW, name); m.visitInsn(Opcodes.DUP);
        v = 0;
        for (Type t : caps) { m.visitVarInsn(t.getOpcode(Opcodes.ILOAD), v); v += t.getSize(); }
        m.visitMethodInsn(Opcodes.INVOKESPECIAL, name, "<init>", init, false);
        m.visitInsn(Opcodes.ARETURN); m.visitMaxs(0, 0); m.visitEnd();

        m = w.visitMethod(Opcodes.ACC_PUBLIC, d.name, sam.getDescriptor(), null, null);
        m.visitCode();
        for (int i = 0; i < caps.length; i++) { m.visitVarInsn(Opcodes.ALOAD, 0); m.visitFieldInsn(Opcodes.GETFIELD, name, "f" + i, caps[i].getDescriptor()); }
        Type[] from = sam.getArgumentTypes(), to = real.getArgumentTypes();
        v = 1;
        for (int i = 0; i < from.length; i++) {
            m.visitVarInsn(from[i].getOpcode(Opcodes.ILOAD), v); v += from[i].getSize();
            if (!from[i].equals(to[i])) m.visitTypeInsn(Opcodes.CHECKCAST, to[i].getInternalName());
        }
        boolean itf = h.isInterface();
        int op = h.getTag() == Opcodes.H_INVOKESTATIC ? Opcodes.INVOKESTATIC : itf ? Opcodes.INVOKEINTERFACE : Opcodes.INVOKEVIRTUAL;
        m.visitMethodInsn(op, h.getOwner(), h.getName(), h.getDesc(), itf);
        Type got = Type.getReturnType(h.getDesc()), want = sam.getReturnType();
        if (want.getSort() == Type.VOID && got.getSort() != Type.VOID) m.visitInsn(got.getSize() == 2 ? Opcodes.POP2 : Opcodes.POP);
        else if (!want.equals(got)) throw new IllegalStateException(got + " -> " + want);
        m.visitInsn(want.getOpcode(Opcodes.IRETURN)); m.visitMaxs(0, 0); m.visitEnd();
        w.visitEnd();
        return w.toByteArray();
    }
}
