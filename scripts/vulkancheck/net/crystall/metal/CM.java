package net.crystall.metal;

import java.lang.reflect.Field;

import sun.misc.Unsafe;

/**
 * Asks Crystall Vulkan for a picture without Minecraft: scripts/emulator_check.sh runs it with app_process in the emulator.
 * The game itself needs somebody's own account, so this is as far as GitHub can go on Android. The names are the ones of the mod.
 */
public final class CM {
    static native String init(long window);
    static native int limit(int what);
    static native int name(String name);
    static native long newBuffer(long size, int usage);
    static native long contents(long buffer);
    static native long newTexture(int format, int w, int h, int layers, int mips, int usage, String label);
    static native long newView(long texture, int base, int levels);
    static native long newPipeline(String label, String vs, String fs, int[] state, float biasConst, float biasSlope, String[] attrNames, int[] attrInfo,
                                   String[] texelNames, int[] texelFormats, int[] targets, int[] formats);
    static native boolean pipelineOk(long pipeline);
    static native long submit(long block, int length);
    static native boolean await(long serial, long nanos);

    private static Unsafe memory;
    private static long block, at;

    private static void i(int... all) {
        for (int x : all) {
            memory.putInt(at, x);
            at += 4;
        }
    }

    private static void l(long... all) {
        for (long x : all) {
            memory.putLong(at, x);
            at += 8;
        }
    }

    public static void main(String[] args) throws Exception {
        Field f = Unsafe.class.getDeclaredField("theUnsafe");
        f.setAccessible(true);
        memory = (Unsafe) f.get(null);
        System.load(args[0] + "/libc++_shared.so");
        System.load(args[0] + "/libcrystallvulkan.so");
        String gpu = init(0);
        if (gpu == null) {
            System.out.println("VULKAN no: it did not start");
            System.exit(1);
        }
        String vs = "#version 330\nlayout(std140) uniform Tint { vec4 tint; };\nout vec4 c;\nvoid main() {\n"
            + "    vec2 q = vec2((gl_VertexID << 1) & 2, gl_VertexID & 2);\n    c = tint;\n    gl_Position = vec4(q - 1.0, 0.0, 1.0);\n}\n";
        String fs = "#version 330\nin vec4 c;\nout vec4 color;\nvoid main() { color = c; }\n";
        long pipeline = newPipeline("check", vs, fs, new int[] {3, 0, 0, 0, 7, 0, -1, 0, 0}, 0, 0, new String[0], new int[0], new String[0], new int[0],
            new int[] {15, 0, 1, 0, 1, 0}, new int[0]);
        long picture = newTexture(70, 64, 64, 1, 1, 8 | 4 | 2 | 1, "picture"), view = newView(picture, 0, 1);
        long tint = newBuffer(256, 1 | 2 | 128), out = newBuffer(64 * 64 * 4, 1 | 8);
        long p = contents(tint);
        float[] color = {1, 0.5f, 0, 1};
        for (int n = 0; n < 4; n++) memory.putFloat(p + n * 4, color[n]);
        block = at = submit(0, 0);
        i(1, 1);  // a pass that starts blue
        l(view, 0);
        i(0xff0000ff, 0);
        l(Double.doubleToLongBits(1));
        i(3, 0);
        l(pipeline);
        i(4, name("Tint"));
        l(tint, 0);
        i(10, 1, 0, 3);  // half of the picture is covered
        i(2, 0);
        i(15, 0);
        l(picture, out, 0);
        i(0, 0, 64, 64);
        i(19, 0);
        l(1);
        submit(block, (int) (at - block));
        boolean ok = await(1, 20_000_000_000L);
        long pixels = contents(out);
        int drawn = memory.getInt(pixels + 8), empty = memory.getInt(pixels + (63 * 64 + 63) * 4);
        System.out.printf("VULKAN %s: %s, finished %b, pipeline %b, drawn %08x, empty %08x%n",
            ok && (drawn == 0xff0080ff || drawn == 0xff007fff) && empty == 0xffff0000 ? "ok" : "no", gpu, ok, pipelineOk(pipeline), drawn, empty);
        System.exit(0);
    }
}
