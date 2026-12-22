package soundcontrol;

import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.client.sound.SoundInstance;
import net.minecraft.client.sound.TickableSoundInstance;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.registry.Registries;
import net.minecraft.sound.BlockSoundGroup;
import net.minecraft.sound.SoundEvent;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.WorldSavePath;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import org.joml.Matrix4f;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public final class Compat {
    private Compat() {}

    public record Frame(double camX, double camY, double camZ, Matrix4f viewProj) {}
    public record Target(String id, String label, List<String> soundIds, double x, double y, double z, boolean block) {}

    private static MinecraftClient client() { return MinecraftClient.getInstance(); }

    public static List<String> clientSoundIds() {
        List<String> ids = new ArrayList<>();
        for (Identifier id : client().getSoundManager().getKeys()) ids.add(id.toString());
        return ids;
    }

    public static List<String> registrySoundIds() {
        List<String> ids = new ArrayList<>();
        for (Identifier id : Registries.SOUND_EVENT.getIds()) ids.add(id.toString());
        return ids;
    }

    public static List<String> entityTypeIds() {
        List<String> ids = new ArrayList<>();
        for (Identifier id : Registries.ENTITY_TYPE.getIds()) ids.add(id.toString());
        return ids;
    }

    public static String modName(String namespace) { return Platform.modName(namespace); }

    public static Object playPreview(String id) {
        Identifier parsed = Identifier.tryParse(id);
        if (parsed == null) return null;
        SoundInstance sound = PositionedSoundInstance.master(SoundEvent.of(parsed), 1.0F, 1.0F);
        client().getSoundManager().play(sound);
        return sound;
    }

    public static boolean isPlaying(Object handle) {
        if (!(handle instanceof SoundInstance sound)) return false;
        if (client().getSoundManager().isPlaying(sound)) return true;
        return sound instanceof TickableSoundInstance tickable && !tickable.isDone();
    }

    public static void stop(Object handle) {
        if (handle instanceof SoundInstance sound) client().getSoundManager().stop(sound);
    }

    public static void stopSound(String id) {
        Identifier parsed = Identifier.tryParse(id);
        if (parsed != null) client().getSoundManager().stopSounds(parsed, null);
    }

    public static double[] soundPos(Object handle) {
        if (handle instanceof SoundInstance sound) return new double[]{sound.getX(), sound.getY(), sound.getZ()};
        return new double[3];
    }

    public static double soundVolume(Object handle) {
        try {
            return handle instanceof SoundInstance sound ? sound.getVolume() : 1.0;
        } catch (RuntimeException notResolvedYet) {
            return 1.0;
        }
    }

    public static boolean isRelative(Object handle) {
        return handle instanceof SoundInstance sound && sound.isRelative();
    }

    public static String soundId(Object handle) {
        if (!(handle instanceof SoundInstance sound)) return null;
        Identifier id = sound.getId();
        return id == null ? null : id.toString();
    }

    public static void setScreen(Screen screen) { client().setScreen(screen); }
    public static boolean noScreen() { return client().currentScreen == null; }

    public static void overlay(String key, Object... args) {
        if (client().player != null) client().player.sendMessage(Text.translatable(key, args), true);
    }

    public static void copy(String text) { client().keyboard.setClipboard(text); }

    public static boolean inWorld() { return client().world != null && client().player != null; }

    public static String dimensionKey() {
        return client().world == null ? "" : client().world.getRegistryKey().getValue().toString();
    }

    public static double[] playerPos() {
        PlayerEntity player = client().player;
        return player == null ? null : new double[]{player.getX(), player.getY(), player.getZ()};
    }

    public static Object singleplayerServer() { return client().getServer(); }

    public static Path singleplayerRoot(Object server) {
        return server instanceof net.minecraft.server.MinecraftServer s ? s.getSavePath(WorldSavePath.ROOT) : null;
    }

    public static String remoteAddress() {
        var entry = client().getCurrentServerEntry();
        return entry == null ? null : entry.address;
    }

    private static String soundEventId(SoundEvent event) {
        if (event == null) return null;
        Identifier id = event.id();
        return id == null ? null : id.toString();
    }

    public static Target crosshairTarget() {
        MinecraftClient mc = client();
        if (mc.world == null || mc.player == null) return null;
        HitResult hit = mc.crosshairTarget;
        if (hit instanceof BlockHitResult blockHit && hit.getType() == HitResult.Type.BLOCK) {
            BlockState state = mc.world.getBlockState(blockHit.getBlockPos());
            BlockSoundGroup group = state.getSoundGroup();
            Set<String> ids = new LinkedHashSet<>();
            for (SoundEvent event : new SoundEvent[]{group.getBreakSound(), group.getStepSound(), group.getPlaceSound(), group.getHitSound(), group.getFallSound()}) {
                String id = soundEventId(event);
                if (id != null) ids.add(id);
            }
            Identifier blockId = Registries.BLOCK.getId(state.getBlock());
            String prefix = blockId.getNamespace() + ":block." + blockId.getPath() + ".";
            for (String id : clientSoundIds()) if (id.startsWith(prefix)) ids.add(id);
            var pos = blockHit.getBlockPos();
            return new Target(blockId.toString(), state.getBlock().getName().getString(), new ArrayList<>(ids),
                    pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, true);
        }
        if (hit instanceof EntityHitResult entityHit && entityHit.getEntity() instanceof LivingEntity living
                && !(living instanceof PlayerEntity)) {
            Entity entity = entityHit.getEntity();
            String entityId = Registries.ENTITY_TYPE.getId(entity.getType()).toString();
            return new Target(entityId, entity.getName().getString(), new ArrayList<>(EntitySoundResolver.resolve(living)),
                    entity.getX(), entity.getY(), entity.getZ(), false);
        }
        return null;
    }

    public static final int ICON_POWER_ON = 0, ICON_POWER_OFF = 1, ICON_EYE = 2, ICON_EYE_OFF = 3, ICON_SPHERE = 4,
            ICON_BOX = 5, ICON_NOTE = 6, ICON_TRASH = 7, ICON_PIN = 8, ICON_PLUS = 9, ICON_CONFIRM = 10, ICON_ANCHOR = 11, ICON_CLOCK = 12;
    private static final Identifier ICONS = Identifier.of("soundcontrol", "textures/gui/anchor_icons.png");

    public static void icon(net.minecraft.client.gui.DrawContext g, int index, int x, int y) {
        g.drawTexture(net.minecraft.client.render.RenderLayer::getGuiTextured, ICONS, x, y, index * 16.0F, 0.0F, 16, 16, 208, 16);
    }

    public static void batch(net.minecraft.client.gui.DrawContext g, Runnable drawing) {
        drawing.run();
    }

    public static void line(net.minecraft.client.gui.DrawContext g, float x0, float y0, float x1, float y1, float width, int color) {
        float length = (float) Math.hypot(x1 - x0, y1 - y0);
        if (length < 0.01F) return;
        float angle = (float) Math.atan2(y1 - y0, x1 - x0);
        var pose = g.getMatrices();
        pose.push();
        pose.translate(x0, y0, 0.0F);
        pose.peek().getPositionMatrix().rotateZ(angle);
        pose.translate(0.0F, -width / 2, 0.0F);
        pose.scale(length, width, 1.0F);
        g.fill(0, 0, 1, 1, color);
        pose.pop();
    }

    public static boolean rayClear(double x0, double y0, double z0, double x1, double y1, double z1) {
        if (client().world == null || client().player == null) return true;
        var hit = client().world.raycast(new net.minecraft.world.RaycastContext(new net.minecraft.util.math.Vec3d(x0, y0, z0), new net.minecraft.util.math.Vec3d(x1, y1, z1),
                net.minecraft.world.RaycastContext.ShapeType.VISUAL, net.minecraft.world.RaycastContext.FluidHandling.NONE, client().player));
        return hit.getType() == HitResult.Type.MISS;
    }

    public static double surface(int x, int y, int z) {
        if (client().world == null) return Double.NaN;
        var pos = new net.minecraft.util.math.BlockPos(x, y, z);
        BlockState state = client().world.getBlockState(pos);
        var shape = state.getCollisionShape(client().world, pos);
        if (!shape.isEmpty()) return y + shape.getMax(net.minecraft.util.math.Direction.Axis.Y);
        return state.getFluidState().isEmpty() ? Double.NaN : y + 0.9;
    }

    public static Frame frame() {
        MinecraftClient mc = client();
        if (mc.gameRenderer == null || mc.gameRenderer.getCamera() == null) return null;
        var camera = mc.gameRenderer.getCamera();
        var pos = camera.getPos();
        Matrix4f view = new Matrix4f().rotation(camera.getRotation().conjugate(new org.joml.Quaternionf()));
        float partial = mc.getRenderTickCounter().getTickDelta(true);
        Matrix4f projection = mc.gameRenderer.getBasicProjectionMatrix(((soundcontrol.mixin.GameRendererAccessor) mc.gameRenderer).soundcontrol$getFov(camera, partial, true));
        return new Frame(pos.x, pos.y, pos.z, new Matrix4f(projection).mul(view));
    }
}
