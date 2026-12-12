package co.fax.wang;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.LiquidBlockContainer;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Shared client-side, multiplayer-safe block placement (the Litematica approach): select/swap the
 * block into the hand and send a normal "use item on the support block's face" interaction so the
 * server validates and places it. Used by both the gradient and noise placers.
 *
 * <p>{@link #placeInAir} needs no support block: the clicked cell is the target itself. Air (and
 * any replaceable block) is "replace-clicked", so the server places right into it — vanilla only
 * checks reach and that the hit point lies within the clicked cell.
 */
public final class BlockPlacement {

    private BlockPlacement() {}

    private static volatile boolean placing = false;

    /** True while we are issuing our own placement interaction (so the click-cancel callbacks pass). */
    public static boolean isPlacing() {
        return placing;
    }

    /** Place the block held in inventory {@code slot} against {@code support}'s {@code dir} face. */
    public static void place(Minecraft mc, LocalPlayer player, int slot, BlockPos support, Direction dir) {
        Vec3 loc = new Vec3(
                support.getX() + 0.5 + dir.getStepX() * 0.5,
                support.getY() + 0.5 + dir.getStepY() * 0.5,
                support.getZ() + 0.5 + dir.getStepZ() * 0.5);
        use(mc, player, slot, new BlockHitResult(loc, dir, support, false));
    }

    /**
     * Place the block held in inventory {@code slot} directly into the empty {@code cell}, with no
     * neighbour to click against. {@code face} orients directional blocks (logs, pillars) as if
     * that face had been clicked.
     */
    public static void placeInAir(Minecraft mc, LocalPlayer player, int slot, BlockPos cell, Direction face) {
        use(mc, player, slot, new BlockHitResult(Vec3.atCenterOf(cell), face, cell, false));
    }

    private static void use(Minecraft mc, LocalPlayer player, int slot, BlockHitResult hit) {
        withSlot(mc, player, slot, () -> mc.gameMode.useItemOn(player, InteractionHand.MAIN_HAND, hit));
    }

    /** What {@link #pour} did. */
    public enum Pour { POURED, NO_SUPPORT, FAILED }

    /**
     * Empty the water / lava bucket in inventory {@code slot} into {@code cell}.
     *
     * <p>A bucket is not placed like a block: the server ignores where the client says it
     * clicked and casts its own ray along the player's look, pouring beside the block face that
     * ray hits. So this looks for a face next to the cell the player can really see within
     * reach, turns to it for the one packet, and turns back. That works on any server.
     *
     * <p>With no such face (a cell in open air, or over water: the ray passes through fluids)
     * there is nothing a client can send. In single player ({@code inAir}) the bucket is emptied
     * on the integrated server instead, exactly as a dispenser would; on a remote server it is
     * {@link Pour#NO_SUPPORT}.
     */
    public static Pour pour(Minecraft mc, LocalPlayer player, int slot, BlockPos cell, boolean inAir) {
        if (!(player.getInventory().getItem(slot).getItem() instanceof BucketItem bucket)) return Pour.FAILED;
        float[] aim = aimAtFaceBeside(mc, player, cell);
        if (aim != null) {
            float yRot = player.getYRot(), xRot = player.getXRot();
            player.setYRot(aim[0]);
            player.setXRot(aim[1]);
            try {
                withSlot(mc, player, slot, () -> mc.gameMode.useItem(player, InteractionHand.MAIN_HAND));
            } finally {
                player.setYRot(yRot);
                player.setXRot(xRot);
                // The server kept the aim; tell it where the player really looks.
                player.connection.send(new ServerboundMovePlayerPacket.Rot(yRot, xRot, player.onGround(), player.horizontalCollision));
            }
            return Pour.POURED;
        }
        var server = mc.getSingleplayerServer();
        if (server == null || !inAir) return Pour.NO_SUPPORT;
        Fluid fluid = bucket.getContent();
        java.util.UUID who = player.getUUID();
        server.execute(() -> {
            ServerPlayer sp = server.getPlayerList().getPlayer(who);
            if (sp == null) return;
            // The server's own inventory decides: the slot the client chose, else any bucket of
            // that fluid (several cells go out per tick, ahead of the server's answers).
            int from = -1;
            for (int i = -1; i < 36 && from < 0; i++) {
                int at = i < 0 ? slot : i;
                if (sp.getInventory().getItem(at).getItem() instanceof BucketItem b && b.getContent() == fluid) from = at;
            }
            if (from < 0) return;
            ItemStack st = sp.getInventory().getItem(from);
            BucketItem b = (BucketItem) st.getItem();
            Level level = sp.level();
            if (!level.mayInteract(sp, cell) || !b.emptyContents(sp, level, cell, null)) return;
            b.checkExtraContent(sp, level, st, cell);
            if (!sp.hasInfiniteMaterials()) sp.getInventory().setItem(from, new ItemStack(Items.BUCKET));
        });
        // Several cells go out per tick: mark the bucket spent now so it isn't picked twice.
        if (!player.hasInfiniteMaterials()) player.getInventory().setItem(slot, new ItemStack(Items.BUCKET));
        return Pour.POURED;
    }

    private static final double[][] FACE_SPOTS = {{0, 0}, {0.3, 0.3}, {-0.3, 0.3}, {0.3, -0.3}, {-0.3, -0.3}};

    /**
     * Yaw and pitch that look at a solid face touching {@code cell}, such that a ray from the
     * eye hits that face first within block reach (what the server will cast); null when none.
     */
    private static float[] aimAtFaceBeside(Minecraft mc, LocalPlayer player, BlockPos cell) {
        Vec3 eye = player.getEyePosition();
        double reach = player.blockInteractionRange();
        for (Direction d : Direction.values()) {
            BlockPos support = cell.relative(d);
            var state = mc.level.getBlockState(support);
            // A replaceable block is poured into, and a waterloggable one takes the water itself.
            if (state.canBeReplaced() || state.getBlock() instanceof LiquidBlockContainer) continue;
            Direction face = d.getOpposite();
            Vec3 centre = Vec3.atCenterOf(support).add(face.getStepX() * 0.5, face.getStepY() * 0.5, face.getStepZ() * 0.5);
            for (double[] o : FACE_SPOTS) {
                Vec3 at = switch (face.getAxis()) {
                    case X -> centre.add(0, o[0], o[1]);
                    case Y -> centre.add(o[0], 0, o[1]);
                    case Z -> centre.add(o[0], o[1], 0);
                };
                Vec3 to = at.subtract(eye);
                if (to.lengthSqr() > (reach - 0.1) * (reach - 0.1) || to.lengthSqr() < 1e-6) continue;
                float yRot = (float) (Mth.atan2(to.z, to.x) * (180 / Math.PI)) - 90f;
                float xRot = (float) -(Mth.atan2(to.y, Math.sqrt(to.x * to.x + to.z * to.z)) * (180 / Math.PI));
                Vec3 end = eye.add(Vec3.directionFromRotation(xRot, yRot).scale(reach));
                BlockHitResult hit = mc.level.clip(new ClipContext(eye, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
                if (hit.getType() == HitResult.Type.BLOCK && hit.getBlockPos().equals(support) && hit.getDirection() == face) {
                    return new float[]{yRot, xRot};
                }
            }
        }
        return null;
    }

    private static void withSlot(Minecraft mc, LocalPlayer player, int slot, Runnable action) {
        Inventory inv = player.getInventory();
        int selSlot = inv.getSelectedSlot();
        boolean fromInventory = slot >= 9; // main inventory needs swapping into the held hotbar slot
        int menuId = player.inventoryMenu.containerId;
        placing = true;
        try {
            if (fromInventory) {
                mc.gameMode.handleContainerInput(menuId, slot, selSlot, ContainerInput.SWAP, player);
            } else {
                inv.setSelectedSlot(slot);
            }
            action.run();
        } finally {
            if (fromInventory) {
                mc.gameMode.handleContainerInput(menuId, slot, selSlot, ContainerInput.SWAP, player);
            } else {
                inv.setSelectedSlot(selSlot);
            }
            placing = false;
        }
    }

}
