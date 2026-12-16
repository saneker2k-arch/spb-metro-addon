package ru.spbmetro.addon;

import net.fabricmc.api.ModInitializer;
import net.minecraft.block.AbstractBlock;
import net.minecraft.block.Block;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemGroup;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.Identifier;
import net.minecraft.util.registry.Registry;
import net.minecraft.text.Text;
import net.minecraft.block.BlockState;
import net.minecraft.block.HorizontalFacingBlock;
import net.minecraft.block.enums.BlockHalf;
import net.minecraft.block.BlockRenderType;
import net.minecraft.block.ShapeContext;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.world.World;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.BooleanProperty;
import net.minecraft.state.property.DirectionProperty;
import net.minecraft.util.math.intprovider.UniformIntProvider;
import net.minecraft.block.BlockWithEntity;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.sound.SoundEvents;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.math.random.Random;
import net.minecraft.block.Blocks;
import net.minecraft.item.ItemGroup;

public class SpBMetroAddon implements ModInitializer {
    public static final String MOD_ID = "spb_metro_addon";

    public static final Item TICKET = registerItem("metro_ticket",
            new Item(new Item.Settings().maxCount(16)));
    public static final Block TICKET_MACHINE = registerBlock("ticket_machine",
            new TicketMachineBlock(AbstractBlock.Settings.copy(Blocks.IRON_BLOCK).strength(3.0f)));
    public static final Block TOP_UP_TERMINAL = registerBlock("top_up_terminal",
            new SimpleMetroBlock(AbstractBlock.Settings.copy(Blocks.IRON_BLOCK).strength(3.0f)));
    public static final Block TRIPOD_TURNSTILE = registerBlock("tripod_turnstile",
            new TurnstileBlock(AbstractBlock.Settings.copy(Blocks.IRON_BLOCK).strength(3.0f).nonOpaque()));
    public static final Block GLASS_TURNSTILE = registerBlock("glass_turnstile",
            new TurnstileBlock(AbstractBlock.Settings.copy(Blocks.IRON_BLOCK).strength(3.0f).nonOpaque()));

    private static Item registerItem(String name, Item item) {
        return Registry.register(Registry.ITEM, new Identifier(MOD_ID, name), item);
    }
    private static Block registerBlock(String name, Block block) {
        Registry.register(Registry.BLOCK, new Identifier(MOD_ID, name), block);
        Registry.register(Registry.ITEM, new Identifier(MOD_ID, name),
                new BlockItem(block, new Item.Settings()));
        return block;
    }

    @Override public void onInitialize() {
        System.out.println("[SPb Metro Addon] Санкт-Петербургское метро загружено.");
    }

    public static class SimpleMetroBlock extends HorizontalFacingBlock {
        public SimpleMetroBlock(Settings settings) {
            super(settings);
            setDefaultState(getStateManager().getDefaultState().with(FACING, Direction.NORTH));
        }
        @Override protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
            builder.add(FACING);
        }
        @Override public BlockState getPlacementState(net.minecraft.item.ItemPlacementContext ctx) {
            return getDefaultState().with(FACING, ctx.getPlayerFacing().getOpposite());
        }
        @Override public ActionResult onUse(BlockState state, World world, BlockPos pos,
                PlayerEntity player, Hand hand, BlockHitResult hit) {
            if (!world.isClient) player.sendMessage(Text.literal("§bПетербургский метрополитен\n§fТерминал пополнения: интерфейс оплаты будет добавлен в следующем этапе."), true);
            return ActionResult.SUCCESS;
        }
    }

    public static class TicketMachineBlock extends SimpleMetroBlock {
        public TicketMachineBlock(Settings settings) { super(settings); }
        @Override public ActionResult onUse(BlockState state, World world, BlockPos pos,
                PlayerEntity player, Hand hand, BlockHitResult hit) {
            if (world.isClient) return ActionResult.SUCCESS;
            // Прототип экономики в стиле MTR: 1 изумруд пополняет запас на 10 поездок.
            if (player.getAbilities().creativeMode) {
                player.getInventory().offerOrDrop(new ItemStack(TICKET));
                player.sendMessage(Text.literal("§aПолучен билет (творческий режим)."), true);
                return ActionResult.CONSUME;
            }
            int count = 0;
            for (int i = 0; i < player.getInventory().size(); i++) {
                ItemStack stack = player.getInventory().getStack(i);
                if (stack.isOf(Items.EMERALD)) count += stack.getCount();
            }
            if (count < 1) {
                player.sendMessage(Text.literal("§cНедостаточно средств. Нужно 1 изумруд за поездку."), true);
                return ActionResult.CONSUME;
            }
            int remaining = 1;
            for (int i = 0; i < player.getInventory().size() && remaining > 0; i++) {
                ItemStack stack = player.getInventory().getStack(i);
                if (stack.isOf(Items.EMERALD)) {
                    int take = Math.min(remaining, stack.getCount());
                    stack.decrement(take);
                    remaining -= take;
                }
            }
            player.getInventory().offerOrDrop(new ItemStack(TICKET, 10));
            player.sendMessage(Text.literal("§aБаланс пополнен: +10 поездок за 1 изумруд!"), true);
            world.playSound(null, pos, SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP, SoundCategory.BLOCKS, 0.7f, 1.2f);
            return ActionResult.CONSUME;
        }
    }

    public static class TurnstileBlock extends SimpleMetroBlock {
        public static final BooleanProperty OPEN = BooleanProperty.of("open");
        public TurnstileBlock(Settings settings) {
            super(settings);
            setDefaultState(getDefaultState().with(OPEN, false));
        }
        @Override protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
            builder.add(FACING, OPEN);
        }
        @Override public ActionResult onUse(BlockState state, World world, BlockPos pos,
                PlayerEntity player, Hand hand, BlockHitResult hit) {
            if (world.isClient) return ActionResult.SUCCESS;
            ItemStack held = player.getStackInHand(hand);
            if (player.getAbilities().creativeMode) {
                open(world, pos, state);
                player.sendMessage(Text.literal("§aПроход открыт."), true);
                return ActionResult.CONSUME;
            }
            if (held.isOf(TICKET)) {
                held.decrement(1);
                open(world, pos, state);
                player.sendMessage(Text.literal("§aБилет принят. Проходите!"), true);
                world.playSound(null, pos, SoundEvents.BLOCK_IRON_DOOR_OPEN, SoundCategory.BLOCKS, 0.8f, 1.2f);
            } else {
                player.sendMessage(Text.literal("§cБилет не обнаружен. Приложите билет к считывателю."), true);
                world.playSound(null, pos, SoundEvents.BLOCK_NOTE_BLOCK_BASS, SoundCategory.BLOCKS, 0.5f, 0.7f);
            }
            return ActionResult.CONSUME;
        }
        private void open(World world, BlockPos pos, BlockState state) {
            world.setBlockState(pos, state.with(OPEN, true), Block.NOTIFY_ALL);
            if (world instanceof ServerWorld server) {
                server.scheduleBlockTick(pos, this, 30);
            }
        }
        @Override public void scheduledTick(BlockState state, ServerWorld world, BlockPos pos, Random random) {
            world.setBlockState(pos, state.with(OPEN, false), Block.NOTIFY_ALL);
        }
    }
}
