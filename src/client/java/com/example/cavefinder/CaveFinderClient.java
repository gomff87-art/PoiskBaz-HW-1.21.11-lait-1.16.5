package com.example.cavefinder;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;

import java.util.*;

public class CaveFinderClient implements ClientModInitializer {
    private static final int MIN_Y = 0, MAX_Y = 50, RADIUS = 48;
    private static final int MIN_SIZE = 8, MAX_SIZE = 600;
    private static final double MIN_FILL = 0.75;
    private static final int MAX_DIM = 24;
    private static final int[][] DIRS = {{1,0,0},{-1,0,0},{0,1,0},{0,-1,0},{0,0,1},{0,0,-1}};

    private static final Set<Block> NATURAL = Set.of(
        Blocks.STONE, Blocks.DEEPSLATE, Blocks.DIRT, Blocks.GRAVEL, Blocks.ANDESITE,
        Blocks.DIORITE, Blocks.GRANITE, Blocks.TUFF, Blocks.BEDROCK, Blocks.COBBLED_DEEPSLATE,
        Blocks.COAL_ORE, Blocks.IRON_ORE, Blocks.COPPER_ORE, Blocks.GOLD_ORE,
        Blocks.REDSTONE_ORE, Blocks.LAPIS_ORE, Blocks.DIAMOND_ORE, Blocks.EMERALD_ORE,
        Blocks.DEEPSLATE_COAL_ORE, Blocks.DEEPSLATE_IRON_ORE, Blocks.DEEPSLATE_COPPER_ORE,
        Blocks.DEEPSLATE_GOLD_ORE, Blocks.DEEPSLATE_REDSTONE_ORE, Blocks.DEEPSLATE_LAPIS_ORE,
        Blocks.DEEPSLATE_DIAMOND_ORE, Blocks.DEEPSLATE_EMERALD_ORE,
        Blocks.WATER, Blocks.LAVA, Blocks.CLAY, Blocks.SAND, Blocks.SANDSTONE,
        Blocks.NETHERRACK, Blocks.SMOOTH_BASALT, Blocks.CALCITE, Blocks.DRIPSTONE_BLOCK
    );

    private final Set<Long> reported = new HashSet<>();
    private int tick = 0;
    private boolean enabled = true;

    @Override
    public void onInitializeClient() {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) ->
            dispatcher.register(ClientCommandManager.literal("cavefinder").executes(ctx -> {
                enabled = !enabled;
                if (enabled) reported.clear();
                ctx.getSource().sendFeedback(Text.literal(
                    "§a[CaveFinder] " + (enabled ? "§fВКЛЮЧЕН" : "§cВЫКЛЮЧЕН")));
                return 1;
            })));

        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (!enabled || mc.player == null || mc.world == null) return;
            if (++tick % 100 != 0) return;
            scan(mc.world, mc.player.getBlockPos(), mc);
        });
    }

    private void scan(ClientWorld w, BlockPos o, MinecraftClient mc) {
        Set<Long> visited = new HashSet<>();
        BlockPos.Mutable p = new BlockPos.Mutable();

        for (int x = o.getX() - RADIUS; x <= o.getX() + RADIUS; x += 2)
        for (int z = o.getZ() - RADIUS; z <= o.getZ() + RADIUS; z += 2)
        for (int y = MIN_Y; y <= MAX_Y; y += 2) {
            p.set(x, y, z);
            if (visited.contains(p.asLong())) continue;
            if (!loaded(w, x, z) || !w.getBlockState(p).isAir()) continue;

            ArrayDeque<BlockPos> q = new ArrayDeque<>();
            q.add(p.toImmutable());
            visited.add(p.asLong());

            int size = 0, artificial = 0;
            int minX = x, maxX = x, minY = y, maxY = y, minZ = z, maxZ = z;
            boolean leaked = false;
            Set<Long> wallSeen = new HashSet<>();

            while (!q.isEmpty()) {
                BlockPos c = q.poll();
                size++;
                minX = Math.min(minX, c.getX()); maxX = Math.max(maxX, c.getX());
                minY = Math.min(minY, c.getY()); maxY = Math.max(maxY, c.getY());
                minZ = Math.min(minZ, c.getZ()); maxZ = Math.max(maxZ, c.getZ());

                if (size > MAX_SIZE || w.isSkyVisible(c)) { leaked = true; break; }

                for (int[] d : DIRS) {
                    BlockPos n = c.add(d[0], d[1], d[2]);
                    if (n.getY() < MIN_Y || n.getY() > MAX_Y || !loaded(w, n.getX(), n.getZ())) {
                        leaked = true; break;
                    }
                    var st = w.getBlockState(n);
                    if (st.isAir()) {
                        if (visited.add(n.asLong())) q.add(n);
                    } else if (wallSeen.add(n.asLong()) && !NATURAL.contains(st.getBlock())) {
                        artificial++;
                    }
                }
                if (leaked) break;
            }
            if (leaked || size < MIN_SIZE) continue;

            int dx = maxX - minX + 1, dy = maxY - minY + 1, dz = maxZ - minZ + 1;
            if (dx > MAX_DIM || dy > MAX_DIM || dz > MAX_DIM) continue;
            double fill = size / (double)(dx * dy * dz);
            if (fill < MIN_FILL) continue;

            int cx = (minX + maxX) / 2, cy = minY, cz = (minZ + maxZ) / 2;
            long key = new BlockPos(cx >> 3, cy >> 3, cz >> 3).asLong();
            if (!reported.add(key)) continue;

            boolean base = artificial > 0;
            mc.player.sendMessage(Text.literal(
                (base ? "§c[БАЗА?] " : "§e[Коробка] ") + "§f" + dx + "x" + dy + "x" + dz
                + " §7(неест. блоков: " + artificial + ") §eXYZ: " + cx + ", " + cy + ", " + cz), false);
        }
    }

    private boolean loaded(ClientWorld w, int x, int z) {
        return w.getChunkManager().isChunkLoaded(x >> 4, z >> 4);
    }
                                       }
