package space.ajcool.anvildisenchant;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LevelEvent;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

public class AnvilDisenchant
{
    public static final String MOD_ID = "anvil_disenchant";
    public static final String MOD_NAME = "AnvilDisenchant";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    public static void init()
    {
        List<String> initMessages = List.of(
                "Woah! I'm alive!? Just kidding, but I did spend a few cycles printing this line on start up. <3",
                "!!ENEMY AI DETECTED!! INITIATING CRASH SEQUENCE IN 3... 2... 1... ... ... " +
                        "This is just the startup message, what did you expect to happen?",
                "No anvils were harmed in the loading of this mod... Why are you looking at that sign!? " +
                        "Hey! Dont look at that! ......... \"Days since last anvil injury: " +
                        ThreadLocalRandom.current().nextInt(365) + "\"",
                "Imagine being a famous person and then telling your colleague to replace a sticker on their laptop " +
                        "with one of your face... And you signed it... I'm just saying I wouldn't " +
                        "be impressed. Anyways... Anvil Disenchant is loaded :)"
        );

        String logMessage = initMessages.get(ThreadLocalRandom.current().nextInt(initMessages.size()));

        LOGGER.info("[{}] {}", MOD_NAME, logMessage);
    }

    public static void crush(Level level, BlockPos pos, BlockState state, FallingBlockEntity entity)
    {
        // Check that we're on the server, otherwise return early.
        if (!(level instanceof ServerLevel serverLevel)) return;

        // The anvil has to fall at least two blocks.
        int fallDistance = entity.getStartPos().getY() - pos.getY();
        if (fallDistance <= 1) return;

        // Make sure the anvil is falling onto something with a blast resistance equal to obsidian or higher.
        BlockState below = level.getBlockState(pos.below());
        if (below.getBlock().getExplosionResistance() < Blocks.OBSIDIAN.getExplosionResistance()) return;

        AABB crushArea = new AABB(pos);
        crushArea = crushArea.inflate(1, 1, 1);

        List<ItemEntity> crushedItems = serverLevel.getEntitiesOfClass(ItemEntity.class, crushArea);

        // If there are no enchanted items, return.
        List<ItemEntity> enchantedItems = getValidEnchantedItemEntities(crushedItems);

        if (enchantedItems.isEmpty()) return;

        // If there are more than 1 enchanted items, break the anvil.
        if (enchantedItems.size() > 1)
        {
            breakAnvil(level, pos, state, entity, serverLevel);
            return;
        }

        // There should only be one enchanted item, so we can just get the first entry.
        ItemEntity enchantedItemEntity = enchantedItems.getFirst();
        ItemStack enchantedItem = enchantedItemEntity.getItem().copy();

        ItemEnchantments enchantments = EnchantmentHelper.getEnchantmentsForCrafting(enchantedItem);

        // I really liked lambdas when they were introduced in Java 8... I think we've gone too far though.
        List<Holder<Enchantment>> validEnchantments = enchantments.keySet().stream()
                .filter(e -> !e.is(EnchantmentTags.CURSE))
                .toList();

        List<ItemEntity> books = crushedItems.stream()
                .filter(e -> e != enchantedItemEntity && e.getItem().is(Items.BOOK))
                .toList();

        int bookCount = books.stream()
                .mapToInt(b -> b.getItem().getCount())
                .sum();

        int bookDebt = validEnchantments.size();

        // If there are not enough books for the enchantments on the item, break the anvil.
        // If the item contains an enchantment higher than the height the anvil is falling, break the anvil.
        int maxEnchantmentLevel = validEnchantments.stream().mapToInt(enchantments::getLevel).max().orElse(0);
        if (enchantedItem.getCount() > 1 || bookCount < bookDebt || fallDistance < maxEnchantmentLevel)
        {
            breakAnvil(level, pos, state, entity, serverLevel);
            return;
        }

        // Iterate over the dropped books in our crush area and take the ones that will become enchanted books.
        payBookDebt(books, bookDebt);

        Vec3 spawnOffset = Vec3.upFromBottomCenterOf(pos, 0.8);
        spawnEnchantedBooks(level, validEnchantments, enchantments, spawnOffset);

        EnchantmentHelper.updateEnchantments(enchantedItem, e -> e.removeIf(validEnchantments::contains));

        boolean hasACurse = enchantments.keySet().stream().anyMatch(e -> e.is(EnchantmentTags.CURSE));
        if (enchantedItem.is(Items.ENCHANTED_BOOK) && !hasACurse)
        {
            // Only transmute the enchanted book into a normal one if there aren't any curses left on it.
            enchantedItem = enchantedItem.transmuteCopy(Items.BOOK);
        }

        enchantedItem.set(DataComponents.REPAIR_COST, 0);
        enchantedItemEntity.setPos(spawnOffset);
        enchantedItemEntity.setItem(enchantedItem);

        // Borrow the jump that new item entities get.
        enchantedItemEntity.push(level.getRandom().nextDouble() * 0.2 - 0.1, 0.2, level.getRandom().nextDouble() * 0.2 - 0.1);
    }

    private static void spawnEnchantedBooks(Level level, List<Holder<Enchantment>> validEnchantments, ItemEnchantments enchantments, Vec3 newPos)
    {
        for (Holder<Enchantment> validEnchantment : validEnchantments)
        {
            int enchantmentLevel = enchantments.getLevel(validEnchantment);
            EnchantmentInstance enchantmentInstance = new EnchantmentInstance(validEnchantment, enchantmentLevel);
            ItemStack newBook = EnchantmentHelper.createBook(enchantmentInstance);
            ItemEntity newItemEntity = new ItemEntity(level, newPos.x, newPos.y, newPos.z, newBook);

            newItemEntity.setDefaultPickUpDelay();

            level.addFreshEntity(newItemEntity);
        }
    }

    private static void payBookDebt(List<ItemEntity> books, int bookDebt)
    {
        for (ItemEntity bookItemEntity : books)
        {
            if (bookDebt <= 0) break;

            ItemStack bookStack = bookItemEntity.getItem().copy();
            int booksToTake = Math.min(bookStack.getCount(), bookDebt);
            bookStack.shrink(booksToTake);
            bookDebt -= booksToTake;

            if (bookStack.isEmpty()) bookItemEntity.discard();
            else bookItemEntity.setItem(bookStack);
        }
    }

    public static boolean moreThanJustCurses(ItemStack itemStack)
    {
        return EnchantmentHelper.getEnchantmentsForCrafting(itemStack).keySet().stream()
                .anyMatch(enchantmentHolder -> !enchantmentHolder.is(EnchantmentTags.CURSE));
    }

    private static List<ItemEntity> getValidEnchantedItemEntities(List<ItemEntity> crushedItems)
    {
        return crushedItems.stream().filter(itemEntity -> moreThanJustCurses(itemEntity.getItem())).toList();
    }

    private static void breakAnvil(Level level, BlockPos pos, BlockState state, FallingBlockEntity entity, ServerLevel serverLevel)
    {
        level.removeBlock(pos, false);
        entity.spawnAtLocation(serverLevel, state.getBlock());
        level.levelEvent(LevelEvent.SOUND_ANVIL_BROKEN, pos, 0);
    }
}
