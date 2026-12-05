package space.ajcool.anvildisenchant;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.world.entity.Entity;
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
import org.jspecify.annotations.NonNull;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

public class AnvilDisenchant
{
    public static final String MOD_ID = "anvil_disenchant";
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

        LOGGER.info(logMessage);
    }

    public static void crush(Level level, BlockPos pos, BlockState state, FallingBlockEntity entity)
    {
        // Check that we're on the server, otherwise return early.
        if (!(level instanceof ServerLevel serverLevel)) return;

        // The anvil has to fall at least two blocks.
        int fallDistance = entity.getStartPos().getY() - pos.getY();
        if (fallDistance <= 1) return;

        // The block the anvil is falling onto something with a blast resistance equal to obsidian or higher.
        BlockState below = level.getBlockState(pos.below());
        if (below.getBlock().getExplosionResistance() < Blocks.OBSIDIAN.getExplosionResistance()) return;

        AABB crushArea = new AABB(pos);
        crushArea = crushArea.inflate(1, 1, 1);

        List<ItemEntity> crushedItems = serverLevel.getEntitiesOfClass(ItemEntity.class, crushArea);

        // If there are no enchanted items, return.
        List<ItemEntity> enchantedItems = getEnchantedItemEntities(crushedItems);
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
                .filter(e -> e.getItem().is(Items.BOOK))
                .toList();

        int bookCount = books.stream()
                .mapToInt(b -> b.getItem().getCount())
                .sum();

        // If there are not enough books for the enchantments on the item, break the anvil.
        // If the item contains an enchantment higher than the height the anvil is falling, break the anvil.
        if (bookCount < validEnchantments.size() || fallDistance < getMaxEnchantLevel(enchantments, validEnchantments))
        {
            breakAnvil(level, pos, state, entity, serverLevel);
            return;
        }

        Vec3 newPos = Vec3.upFromBottomCenterOf(pos, 0.8);

        for (Holder<Enchantment> validEnchantment : validEnchantments)
        {
            ItemEntity bookItemEntity = books.stream().filter(Entity::isAlive).findFirst().orElse(null);
            if (bookItemEntity == null) return;

            int enchantmentLevel = enchantments.getLevel(validEnchantment);

            EnchantmentHelper.updateEnchantments(enchantedItem, e -> e.removeIf(validEnchantment::equals));

            ItemStack bookStack = bookItemEntity.getItem().copy();
            bookStack.shrink(1);

            if (bookStack.isEmpty()) bookItemEntity.discard();
            else bookItemEntity.setItem(bookStack);

            EnchantmentInstance enchantmentInstance = new EnchantmentInstance(validEnchantment, enchantmentLevel);
            ItemStack newBook = EnchantmentHelper.createBook(enchantmentInstance);
            ItemEntity newItemEntity = new ItemEntity(level, newPos.x, newPos.y, newPos.z, newBook);

            newItemEntity.setDefaultPickUpDelay();

            level.addFreshEntity(newItemEntity);
        }

        boolean hasACurse = enchantments.keySet().stream().anyMatch(e -> e.is(EnchantmentTags.CURSE));
        if (enchantedItem.is(Items.ENCHANTED_BOOK) && !hasACurse)
        {
            // Only transmute the book into a normal one if there aren't any curses left on it.
            enchantedItem = enchantedItem.transmuteCopy(Items.BOOK);
        }

        enchantedItem.set(DataComponents.REPAIR_COST, 0);
        enchantedItemEntity.setPos(newPos);
        enchantedItemEntity.setItem(enchantedItem);

        // Borrow the jump that new item entities get.
        enchantedItemEntity.push(level.getRandom().nextDouble() * 0.2 - 0.1, 0.2, level.getRandom().nextDouble() * 0.2 - 0.1);
    }

    private static @NonNull List<ItemEntity> getEnchantedItemEntities(List<ItemEntity> crushedItems)
    {
        List<ItemEntity> enchantedItems = new ArrayList<>();

        for (ItemEntity crushedItem : crushedItems)
        {
            ItemStack itemStack = crushedItem.getItem();

            Set<Holder<Enchantment>> enchantments = EnchantmentHelper.getEnchantmentsForCrafting(itemStack).keySet();
            List<Holder<Enchantment>> validEnchantments = enchantments.stream()
                    .filter(e -> !e.is(EnchantmentTags.CURSE)).toList();

            if (validEnchantments.isEmpty()) continue;

            enchantedItems.add(crushedItem);
        }
        return enchantedItems;
    }

    private static int getMaxEnchantLevel(ItemEnchantments enchantments, List<Holder<Enchantment>> validEnchantments)
    {
        int max = Integer.MIN_VALUE;

        for (Holder<Enchantment> validEnchantment : validEnchantments)
        {
            int enchantmentLevel = enchantments.getLevel(validEnchantment);
            if (enchantmentLevel > max) max = enchantmentLevel;
        }

        return max;
    }

    private static void breakAnvil(Level level, BlockPos pos, BlockState state, FallingBlockEntity entity, ServerLevel serverLevel)
    {
        level.removeBlock(pos, false);
        entity.spawnAtLocation(serverLevel, state.getBlock());
        level.levelEvent(LevelEvent.SOUND_ANVIL_BROKEN, pos, 0);
    }
}
