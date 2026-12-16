package ru.spbmetro.addon;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.block.AbstractBlock;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.block.HorizontalFacingBlock;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.BooleanProperty;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.random.Random;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.world.World;

public class SpBMetroAddon implements ModInitializer {
    public static final String MOD_ID = "spb_metro_addon";
    public static final Identifier BUY_TICKETS = new Identifier(MOD_ID, "buy_tickets");

    public static final Item TICKET = Registry.register(Registries.ITEM,
            new Identifier(MOD_ID, "metro_ticket"), new Item(new Item.Settings().maxCount(64)));

    public static final Block TICKET_MACHINE = registerBlock("ticket_machine",
            new TicketMachineBlock(AbstractBlock.Settings.copy(Blocks.IRON_BLOCK).strength(3.0f)));
    public static final Block TOP_UP_TERMINAL = registerBlock("top_up_terminal",
            new TicketMachineBlock(AbstractBlock.Settings.copy(Blocks.IRON_BLOCK).strength(3.0f)));
    public static final Block TRIPOD_TURNSTILE = registerBlock("tripod_turnstile",
            new TurnstileBlock(AbstractBlock.Settings.copy(Blocks.IRON_BLOCK).strength(3.0f).nonOpaque()));
    public static final Block GLASS_TURNSTILE = registerBlock("glass_turnstile",
            new TurnstileBlock(AbstractBlock.Settings.copy(Blocks.IRON_BLOCK).strength(3.0f).nonOpaque()));

    private static Block registerBlock(String name, Block block) {
        Registry.register(Registries.BLOCK, new Identifier(MOD_ID, name), block);
        Registry.register(Registries.ITEM, new Identifier(MOD_ID, name), new BlockItem(block, new Item.Settings()));
        return block;
    }

    @Override public void onInitialize() {
        ServerPlayNetworking.registerGlobalReceiver(BUY_TICKETS, (server, player, handler, buf, responseSender) -> {
            int emeraldCost = buf.readVarInt();
            BlockPos pos = buf.readBlockPos();
            server.execute(() -> {
                if (emeraldCost != 1 && emeraldCost != 5 && emeraldCost != 10) return;
                if (player.squaredDistanceTo(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) > 64) return;
                Block block = player.getWorld().getBlockState(pos).getBlock();
                if (block != TICKET_MACHINE && block != TOP_UP_TERMINAL) return;
                if (player.getAbilities().creativeMode) {
                    player.getInventory().offerOrDrop(new ItemStack(TICKET, emeraldCost * 10));
                    player.sendMessage(Text.literal("§aВыдано поездок: " + (emeraldCost * 10)), true);
                    return;
                }
                int found = 0;
                for (int i = 0; i < player.getInventory().size(); i++) {
                    ItemStack stack = player.getInventory().getStack(i);
                    if (stack.isOf(Items.EMERALD)) found += stack.getCount();
                }
                if (found < emeraldCost) {
                    player.sendMessage(Text.literal("§cНедостаточно изумрудов. Нужно: " + emeraldCost), true);
                    return;
                }
                int remaining = emeraldCost;
                for (int i = 0; i < player.getInventory().size() && remaining > 0; i++) {
                    ItemStack stack = player.getInventory().getStack(i);
                    if (stack.isOf(Items.EMERALD)) {
                        int take = Math.min(remaining, stack.getCount());
                        stack.decrement(take);
                        remaining -= take;
                    }
                }
                int trips = emeraldCost * 10;
                player.getInventory().offerOrDrop(new ItemStack(TICKET, trips));
                player.sendMessage(Text.literal("§aОплата принята! Получено поездок: " + trips), true);
                player.getWorld().playSound(null, pos, SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP,
                        SoundCategory.BLOCKS, 0.7f, 1.2f);
            });
        });
        System.out.println("[SPb Metro Addon] Санкт-Петербургское метро загружено.");
    }

    public static class TicketMachineBlock extends HorizontalFacingBlock {
        public TicketMachineBlock(Settings settings) {
            super(settings);
            setDefaultState(getStateManager().getDefaultState().with(FACING, Direction.NORTH));
        }
        @Override protected void appendProperties(StateManager.Builder<Block, net.minecraft.block.BlockState> builder) {
            builder.add(FACING);
        }
        @Override public net.minecraft.block.BlockState getPlacementState(net.minecraft.item.ItemPlacementContext ctx) {
            return getDefaultState().with(FACING, ctx.getPlayerFacing().getOpposite());
        }
        @Override public ActionResult onUse(net.minecraft.block.BlockState state, World world, BlockPos pos,
                PlayerEntity player, Hand hand, BlockHitResult hit) {
            return ActionResult.SUCCESS;
        }
    }

    public static class TurnstileBlock extends HorizontalFacingBlock {
        public static final BooleanProperty OPEN = BooleanProperty.of("open");
        public TurnstileBlock(Settings settings) {
            super(settings);
            setDefaultState(getStateManager().getDefaultState().with(FACING, Direction.NORTH).with(OPEN, false));
        }
        @Override protected void appendProperties(StateManager.Builder<Block, net.minecraft.block.BlockState> builder) {
            builder.add(FACING, OPEN);
        }
        @Override public net.minecraft.block.BlockState getPlacementState(net.minecraft.item.ItemPlacementContext ctx) {
            return getDefaultState().with(FACING, ctx.getPlayerFacing().getOpposite());
        }
        @Override public ActionResult onUse(net.minecraft.block.BlockState state, World world, BlockPos pos,
                PlayerEntity player, Hand hand, BlockHitResult hit) {
            if (world.isClient) return ActionResult.SUCCESS;
            ItemStack held = player.getStackInHand(hand);
            if (player.getAbilities().creativeMode || held.isOf(TICKET)) {
                if (!player.getAbilities().creativeMode) held.decrement(1);
                world.setBlockState(pos, state.with(OPEN, true), Block.NOTIFY_ALL);
                if (world instanceof ServerWorld server) server.scheduleBlockTick(pos, this, 30);
                player.sendMessage(Text.literal("§aБилет принят. Проходите!"), true);
                world.playSound(null, pos, SoundEvents.BLOCK_IRON_DOOR_OPEN, SoundCategory.BLOCKS, 0.8f, 1.2f);
            } else {
                player.sendMessage(Text.literal("§cПриложите билет к считывателю."), true);
                world.playSound(null, pos, SoundEvents.BLOCK_NOTE_BLOCK_BASS, SoundCategory.BLOCKS, 0.5f, 0.7f);
            }
            return ActionResult.CONSUME;
        }
        @Override public void scheduledTick(net.minecraft.block.BlockState state, ServerWorld world, BlockPos pos, Random random) {
            world.setBlockState(pos, state.with(OPEN, false), Block.NOTIFY_ALL);
        }
    }
}
