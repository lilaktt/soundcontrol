package soundcontrol.anchor;

import soundcontrol.Compat;
import soundcontrol.SoundConfig;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Text;
import org.joml.Vector4f;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

public class SoundAnchorRenderer {
    private static final int GROUND = 0, EDGE = 1, GRID = 2;
    private static final float[] WIDTH = {2.0f, 1.25f, 0.5f};
    private static final int[] ALPHA = {0xFF, 0xE0, 0x70};
    private static final int INSIDE_GRID_ALPHA = 0xB0;
    private static final float INSIDE_GRID_WIDTH = 0.9f;
    private static final int[] HIDDEN_ALPHA = {0x50, 0x48, 0};
    private static final int OUTSIDE_COLOR = 0x55FFFF;
    private static final int INSIDE_COLOR = 0x55FF55;
    private static final int RIM_PARTS = 48;
    private static final int MAIN_CHECK_MS = 250;
    private static final int GRID_CHECK_MS = 800;
    private static final int MAX_CHECKS = 24;
    private static final long GROUND_REFRESH_MS = 500;
    private static final float NEAR = 0.05f;

    private static final Map<SoundAnchor, Outline> OUTLINES = new WeakHashMap<>();

    private static final class Segment {
        final int kind;
        double x0, y0, z0, x1, y1, z1;
        boolean hidden;
        boolean continues;

        Segment(int kind, double x0, double y0, double z0, double x1, double y1, double z1) {
            this.kind = kind;
            set(x0, y0, z0, x1, y1, z1);
        }

        void set(double x0, double y0, double z0, double x1, double y1, double z1) {
            this.x0 = x0; this.y0 = y0; this.z0 = z0;
            this.x1 = x1; this.y1 = y1; this.z1 = z1;
        }

        void check(Compat.Frame frame) {
            double mx = (x0 + x1) / 2, my = (y0 + y1) / 2, mz = (z0 + z1) / 2;
            double dx = frame.camX() - mx, dy = frame.camY() - my, dz = frame.camZ() - mz;
            double length = Math.sqrt(dx * dx + dy * dy + dz * dz);
            double pull = length < 0.2 ? 0 : 0.1 / length;
            hidden = !Compat.rayClear(frame.camX(), frame.camY(), frame.camZ(), mx + dx * pull, my + dy * pull, mz + dz * pull);
        }
    }

    private static final class Outline {
        String shape = "";
        double[] ground = new double[0];
        long groundAt;
        long checkedAt;
        double mainDue, gridDue;
        int mainCursor, gridCursor;
        final List<Segment> fixed = new ArrayList<>();
        final List<Segment> floor = new ArrayList<>();
        final List<Segment> rim = new ArrayList<>();
        final List<Segment> all = new ArrayList<>();
        final List<Segment> main = new ArrayList<>();
        final List<Segment> grid = new ArrayList<>();
    }

    private record Line(int kind, boolean hidden, float x0, float y0, float x1, float y1) {}

    public static void render(DrawContext context) {
        if (!Compat.inWorld()) return;
        List<SoundAnchor> anchors = SoundConfig.getAnchors();
        if (anchors.isEmpty()) return;
        Compat.Frame frame = Compat.frame();
        if (frame == null) return;

        TextRenderer font = MinecraftClient.getInstance().textRenderer;
        int sw = context.getScaledWindowWidth();
        int sh = context.getScaledWindowHeight();
        String playerDim = Compat.dimensionKey();
        double[] player = Compat.playerPos();

        for (SoundAnchor anchor : anchors) {
            if (!anchor.isEnabled() || !anchor.isShowRadius() || !anchor.isInDimension(playerDim)) continue;
            double dx = anchor.getX() - frame.camX();
            double dy = anchor.getY() - frame.camY();
            double dz = anchor.getZ() - frame.camZ();
            double maxRenderDist = Math.max(anchor.getMaxExtent() * 4.0, 128.0);
            if (dx * dx + dy * dy + dz * dz > maxRenderDist * maxRenderDist) continue;

            boolean inside = player != null && anchor.contains(playerDim, player[0], player[1], player[2]);
            renderOutline(context, anchor, frame, sw, sh, inside ? INSIDE_COLOR : OUTSIDE_COLOR);
            renderLabel(context, font, anchor, frame, sw, sh, inside ? INSIDE_COLOR : OUTSIDE_COLOR);
        }
    }

    private static boolean isBox(SoundAnchor anchor) {
        return "box".equals(anchor.getShapeMode());
    }

    private static void renderOutline(DrawContext context, SoundAnchor anchor, Compat.Frame frame, int sw, int sh, int color) {
        Outline outline = OUTLINES.computeIfAbsent(anchor, key -> new Outline());
        update(outline, anchor, frame);

        long now = System.currentTimeMillis();
        double elapsed = Math.min(100, now - outline.checkedAt);
        outline.checkedAt = now;
        outline.mainDue = Math.min(MAX_CHECKS, outline.mainDue + outline.main.size() * elapsed / MAIN_CHECK_MS);
        outline.gridDue = Math.min(MAX_CHECKS, outline.gridDue + outline.grid.size() * elapsed / GRID_CHECK_MS);
        for (; outline.mainDue >= 1 && !outline.main.isEmpty(); outline.mainDue--) {
            outline.mainCursor = (outline.mainCursor + 1) % outline.main.size();
            outline.main.get(outline.mainCursor).check(frame);
        }
        for (; outline.gridDue >= 1 && !outline.grid.isEmpty(); outline.gridDue--) {
            outline.gridCursor = (outline.gridCursor + 1) % outline.grid.size();
            outline.grid.get(outline.gridCursor).check(frame);
        }

        List<Line> lines = new ArrayList<>();
        int count = outline.all.size();
        for (int i = 0; i < count; i++) {
            Segment first = outline.all.get(i), last = first;
            while (i + 1 < count && outline.all.get(i + 1).continues && outline.all.get(i + 1).hidden == first.hidden) last = outline.all.get(++i);
            if (first.hidden && HIDDEN_ALPHA[first.kind] == 0) continue;
            Line line = project(first, last, frame, sw, sh);
            if (line != null) lines.add(line);
        }
        boolean inside = color == INSIDE_COLOR;
        Compat.batch(context, () -> drawLines(context, lines, color, inside));
    }

    private static void drawLines(DrawContext context, List<Line> lines, int color, boolean inside) {
        for (Line line : lines) {
            if (line.hidden() || line.kind() == GRID) continue;
            Compat.line(context, line.x0(), line.y0(), line.x1(), line.y1(), WIDTH[line.kind()] + 1.0f, 0x70000000);
        }
        for (int kind = GRID; kind >= GROUND; kind--) {
            for (Line line : lines) {
                if (line.kind() != kind) continue;
                int alpha = line.hidden() ? HIDDEN_ALPHA[kind] : ALPHA[kind];
                float width = line.hidden() ? WIDTH[kind] * 0.6f : WIDTH[kind];
                if (inside && kind == GRID) {
                    alpha = INSIDE_GRID_ALPHA;
                    width = INSIDE_GRID_WIDTH;
                }
                Compat.line(context, line.x0(), line.y0(), line.x1(), line.y1(), width, alpha << 24 | color);
            }
        }
    }

    private static void update(Outline outline, SoundAnchor anchor, Compat.Frame frame) {
        boolean box = isBox(anchor);
        String shape = anchor.getX() + "," + anchor.getY() + "," + anchor.getZ() + (box
                ? "b" + anchor.getBoxW() + "," + anchor.getBoxH() + "," + anchor.getBoxD() : "r" + anchor.getRadius());
        boolean changed = !shape.equals(outline.shape);
        if (changed) {
            outline.shape = shape;
            outline.fixed.clear();
            outline.rim.clear();
            outline.groundAt = 0;
            outline.ground = new double[0];
            if (box) buildBox(outline.fixed, anchor);
            else {
                buildSphere(outline.fixed, anchor);
                for (int i = 0; i < RIM_PARTS; i++) outline.rim.add(new Segment(EDGE, 0, 0, 0, 0, 0, 0));
            }
            for (Segment segment : outline.fixed) segment.check(frame);
        }

        long now = System.currentTimeMillis();
        if (now - outline.groundAt >= GROUND_REFRESH_MS) {
            outline.groundAt = now;
            double[] points = groundTrace(anchor);
            if (!Arrays.equals(points, outline.ground)) {
                outline.ground = points;
                outline.floor.clear();
                buildFloor(outline.floor, points);
                for (Segment segment : outline.floor) segment.check(frame);
                changed = true;
            }
        }

        boolean rimVisible = !box && placeRim(outline.rim, anchor, frame);
        if (changed || rimVisible != (outline.all.size() > outline.fixed.size() + outline.floor.size())) {
            outline.all.clear();
            outline.all.addAll(outline.fixed);
            outline.all.addAll(outline.floor);
            if (rimVisible) {
                for (Segment segment : outline.rim) segment.check(frame);
                outline.all.addAll(outline.rim);
            }
            outline.main.clear();
            outline.grid.clear();
            for (Segment segment : outline.all) (segment.kind == GRID ? outline.grid : outline.main).add(segment);
        }
    }

    private static void split(List<Segment> out, int kind, double x0, double y0, double z0, double x1, double y1, double z1) {
        double length = Math.abs(x1 - x0) + Math.abs(y1 - y0) + Math.abs(z1 - z0);
        int parts = Math.max(1, Math.min(kind == EDGE ? 16 : 8, (int) Math.ceil(length / 2)));
        for (int i = 0; i < parts; i++) {
            double a = (double) i / parts, b = (double) (i + 1) / parts;
            Segment segment = new Segment(kind, x0 + (x1 - x0) * a, y0 + (y1 - y0) * a, z0 + (z1 - z0) * a,
                    x0 + (x1 - x0) * b, y0 + (y1 - y0) * b, z0 + (z1 - z0) * b);
            segment.continues = i > 0;
            out.add(segment);
        }
    }

    private static int gridLines(double size) {
        return (int) Math.max(1, Math.min(6, Math.round(size / 4)));
    }

    private static void buildBox(List<Segment> out, SoundAnchor anchor) {
        double x0 = anchor.minX(), x1 = anchor.maxX();
        double y0 = anchor.minY(), y1 = anchor.maxY();
        double z0 = anchor.minZ(), z1 = anchor.maxZ();
        for (double y : new double[]{y0, y1}) {
            split(out, EDGE, x0, y, z0, x1, y, z0);
            split(out, EDGE, x1, y, z0, x1, y, z1);
            split(out, EDGE, x1, y, z1, x0, y, z1);
            split(out, EDGE, x0, y, z1, x0, y, z0);
        }
        for (double x : new double[]{x0, x1}) for (double z : new double[]{z0, z1}) split(out, EDGE, x, y0, z, x, y1, z);

        int nx = gridLines(x1 - x0), ny = gridLines(y1 - y0), nz = gridLines(z1 - z0);
        for (int i = 1; i < nx; i++) {
            double x = x0 + (x1 - x0) * i / nx;
            split(out, GRID, x, y0, z0, x, y1, z0);
            split(out, GRID, x, y0, z1, x, y1, z1);
        }
        for (int i = 1; i < nz; i++) {
            double z = z0 + (z1 - z0) * i / nz;
            split(out, GRID, x0, y0, z, x0, y1, z);
            split(out, GRID, x1, y0, z, x1, y1, z);
        }
        for (int i = 1; i < ny; i++) {
            double y = y0 + (y1 - y0) * i / ny;
            split(out, GRID, x0, y, z0, x1, y, z0);
            split(out, GRID, x1, y, z0, x1, y, z1);
            split(out, GRID, x1, y, z1, x0, y, z1);
            split(out, GRID, x0, y, z1, x0, y, z0);
        }
    }

    private static void buildSphere(List<Segment> out, SoundAnchor anchor) {
        double cx = anchor.getX(), cy = anchor.getY(), cz = anchor.getZ(), r = anchor.getRadius();
        int parts = r > 16 ? 32 : 24;
        double step = 2 * Math.PI / parts;
        for (int degrees : new int[]{-60, -30, 0, 30, 60}) {
            double y = cy + r * Math.sin(Math.toRadians(degrees)), ring = r * Math.cos(Math.toRadians(degrees));
            for (int i = 0; i < parts; i++) {
                double a = i * step, b = (i + 1) * step;
                out.add(new Segment(GRID, cx + Math.cos(a) * ring, y, cz + Math.sin(a) * ring,
                        cx + Math.cos(b) * ring, y, cz + Math.sin(b) * ring));
            }
        }
        for (int plane = 0; plane < 4; plane++) {
            double ux = Math.cos(plane * Math.PI / 4), uz = Math.sin(plane * Math.PI / 4);
            for (int i = 0; i < parts; i++) {
                double a = i * step, b = (i + 1) * step;
                out.add(new Segment(GRID, cx + Math.cos(a) * r * ux, cy + Math.sin(a) * r, cz + Math.cos(a) * r * uz,
                        cx + Math.cos(b) * r * ux, cy + Math.sin(b) * r, cz + Math.cos(b) * r * uz));
            }
        }
    }

    private static boolean placeRim(List<Segment> rim, SoundAnchor anchor, Compat.Frame frame) {
        double r = anchor.getRadius();
        double dx = frame.camX() - anchor.getX(), dy = frame.camY() - anchor.getY(), dz = frame.camZ() - anchor.getZ();
        double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (distance <= r * 1.02) return false;
        dx /= distance; dy /= distance; dz /= distance;
        double flat = Math.sqrt(dx * dx + dz * dz);
        double ux = flat < 1.0e-4 ? 1 : -dz / flat, uz = flat < 1.0e-4 ? 0 : dx / flat;
        double vx = dy * uz, vy = dz * ux - dx * uz, vz = -dy * ux;
        double forward = r * r / distance, ring = r * Math.sqrt(1 - r * r / (distance * distance));
        double cx = anchor.getX() + dx * forward, cy = anchor.getY() + dy * forward, cz = anchor.getZ() + dz * forward;
        for (int i = 0; i < RIM_PARTS; i++) {
            double a = 2 * Math.PI * i / RIM_PARTS, b = 2 * Math.PI * (i + 1) / RIM_PARTS;
            double ca = Math.cos(a) * ring, sa = Math.sin(a) * ring, cb = Math.cos(b) * ring, sb = Math.sin(b) * ring;
            rim.get(i).set(cx + ux * ca + vx * sa, cy + vy * sa, cz + uz * ca + vz * sa,
                    cx + ux * cb + vx * sb, cy + vy * sb, cz + uz * cb + vz * sb);
        }
        return true;
    }

    private static void buildFloor(List<Segment> out, double[] points) {
        int n = points.length / 3;
        Segment last = null;
        int merged = 0;
        for (int i = 0; i < n; i++) {
            int a = i * 3, b = (i + 1) % n * 3;
            double ya = points[a + 1], yb = points[b + 1];
            if (Double.isNaN(ya) || Double.isNaN(yb) || Math.abs(yb - ya) > 4) {
                last = null;
                continue;
            }
            if (Math.abs(yb - ya) < 0.01) {
                if (last != null && merged < 3) {
                    last.set(last.x0, last.y0, last.z0, points[b], yb, points[b + 2]);
                    merged++;
                } else {
                    last = new Segment(GROUND, points[a], ya, points[a + 2], points[b], yb, points[b + 2]);
                    out.add(last);
                    merged = 1;
                }
                continue;
            }
            double mx = (points[a] + points[b]) / 2, mz = (points[a + 2] + points[b + 2]) / 2;
            out.add(new Segment(GROUND, points[a], ya, points[a + 2], mx, ya, mz));
            out.add(new Segment(GROUND, mx, ya, mz, mx, yb, mz));
            last = new Segment(GROUND, mx, yb, mz, points[b], yb, points[b + 2]);
            out.add(last);
            merged = 1;
        }
    }

    private static double[] groundTrace(SoundAnchor anchor) {
        boolean box = isBox(anchor);
        double cx = anchor.getX(), cy = anchor.getY(), cz = anchor.getZ(), r = anchor.getRadius();
        double w = anchor.maxX() - anchor.minX(), d = anchor.maxZ() - anchor.minZ();
        double perimeter = box ? 2 * (w + d) : 2 * Math.PI * r;
        int n = (int) Math.max(48, Math.min(256, Math.ceil(perimeter * 3)));
        double[] points = new double[n * 3];
        double height = cy;
        for (int i = 0; i < n; i++) {
            double x, z, y;
            if (box) {
                double t = perimeter * i / n;
                if (t < w) { x = anchor.minX() + t; z = anchor.minZ(); }
                else if (t < w + d) { x = anchor.maxX(); z = anchor.minZ() + t - w; }
                else if (t < 2 * w + d) { x = anchor.maxX() - (t - w - d); z = anchor.maxZ(); }
                else { x = anchor.minX(); z = anchor.maxZ() - (t - 2 * w - d); }
                y = groundHeight(x, height, z);
                if (y < anchor.minY() - 0.01 || y > anchor.maxY() + 0.01) y = Double.NaN;
            } else {
                double angle = 2 * Math.PI * i / n;
                x = z = y = Double.NaN;
                double guess = height;
                for (int pass = 0; pass < 4; pass++) {
                    double rise = guess - cy;
                    if (Math.abs(rise) >= r) { y = Double.NaN; break; }
                    double ring = Math.sqrt(r * r - rise * rise);
                    x = cx + Math.cos(angle) * ring;
                    z = cz + Math.sin(angle) * ring;
                    y = groundHeight(x, guess, z);
                    if (Double.isNaN(y) || Math.abs(y - guess) < 0.01) break;
                    guess = y;
                }
            }
            if (!Double.isNaN(y)) height = y;
            points[i * 3] = x;
            points[i * 3 + 1] = y + 0.06;
            points[i * 3 + 2] = z;
        }
        return points;
    }

    private static double groundHeight(double x, double from, double z) {
        int bx = (int) Math.floor(x), bz = (int) Math.floor(z), start = (int) Math.floor(from + 0.01);
        double top = Compat.surface(bx, start, bz);
        if (!Double.isNaN(top)) {
            for (int up = 1; up <= 4; up++) {
                double next = Compat.surface(bx, start + up, bz);
                if (Double.isNaN(next)) return top;
                top = next;
            }
            return from;
        }
        for (int down = 1; down <= 12; down++) {
            top = Compat.surface(bx, start - down, bz);
            if (!Double.isNaN(top)) return top;
        }
        return Double.NaN;
    }

    private static Vector4f clip(double x, double y, double z, Compat.Frame frame) {
        return frame.viewProj().transform(new Vector4f((float) (x - frame.camX()), (float) (y - frame.camY()), (float) (z - frame.camZ()), 1.0f));
    }

    private static Line project(Segment s, Segment last, Compat.Frame frame, int sw, int sh) {
        Vector4f a = clip(s.x0, s.y0, s.z0, frame), b = clip(last.x1, last.y1, last.z1, frame);
        if (!Float.isFinite(a.x) || !Float.isFinite(a.y) || !Float.isFinite(a.w)
                || !Float.isFinite(b.x) || !Float.isFinite(b.y) || !Float.isFinite(b.w)) return null;
        if (a.w < NEAR && b.w < NEAR) return null;
        if (a.w < NEAR) a.lerp(b, (NEAR - a.w) / (b.w - a.w));
        else if (b.w < NEAR) b.lerp(a, (NEAR - b.w) / (a.w - b.w));
        double x0 = (a.x / a.w + 1) * 0.5 * sw, y0 = (1 - a.y / a.w) * 0.5 * sh;
        double x1 = (b.x / b.w + 1) * 0.5 * sw, y1 = (1 - b.y / b.w) * 0.5 * sh;
        double from = 0, to = 1, dx = x1 - x0, dy = y1 - y0;
        double[] p = {-dx, dx, -dy, dy}, q = {x0 + 4, sw + 4 - x0, y0 + 4, sh + 4 - y0};
        for (int i = 0; i < 4; i++) {
            if (Math.abs(p[i]) < 1.0e-6) {
                if (q[i] < 0) return null;
                continue;
            }
            double t = q[i] / p[i];
            if (p[i] < 0) from = Math.max(from, t);
            else to = Math.min(to, t);
        }
        if (from >= to) return null;
        return new Line(s.kind, s.hidden, (float) (x0 + dx * from), (float) (y0 + dy * from), (float) (x0 + dx * to), (float) (y0 + dy * to));
    }

    private static void renderLabel(DrawContext context, TextRenderer font, SoundAnchor anchor, Compat.Frame frame, int sw, int sh, int color) {
        Vector4f pos = clip(anchor.getX(), anchor.getY() + 1.5, anchor.getZ(), frame);
        if (!Float.isFinite(pos.w) || pos.w <= NEAR) return;
        int x = (int) ((pos.x / pos.w + 1) * 0.5f * sw), y = (int) ((1 - pos.y / pos.w) * 0.5f * sh);
        if (x < 0 || x > sw || y < 0 || y > sh) return;
        String size = isBox(anchor)
                ? anchor.getBoxW() + "x" + anchor.getBoxH() + "x" + anchor.getBoxD()
                : Text.translatable("text.soundcontrol.anchors.radius").getString() + ": " + anchor.getRadius();
        String info = size + ", " + Text.translatable("text.soundcontrol.anchors.sounds", anchor.getSoundOverrides().size()).getString();
        int half = Math.max(font.getWidth(anchor.getName()), font.getWidth(info)) / 2;
        context.fill(x - half - 3, y - 3, x + half + 3, y + font.fontHeight * 2 + 3, 0x90000000);
        context.drawText(font, anchor.getName(), x - font.getWidth(anchor.getName()) / 2, y, 0xFF000000 | color, true);
        context.drawText(font, info, x - font.getWidth(info) / 2, y + font.fontHeight + 1, 0xFFC0C0C0, true);
    }
}
