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
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LevelEvent;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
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
        if (!(level instanceof ServerLevel serverLevel)) return;

        int fallDistance = entity.getStartPos().getY() - pos.getY();
        if (fallDistance <= 1) return;

        BlockState below = level.getBlockState(pos.below());

        if (!(below.is(Blocks.OBSIDIAN)) && !(below.is(Blocks.CRYING_OBSIDIAN))) return;

        AABB crushArea = new AABB(pos);
        crushArea = crushArea.inflate(1, 1, 1);

        List<ItemEntity> crushedItems = serverLevel.getEntitiesOfClass(ItemEntity.class, crushArea);

        List<ItemEntity> books = new ArrayList<>();
        List<ItemEntity> enchantedItems = new ArrayList<>();

        for (ItemEntity crushedItem : crushedItems)
        {
            ItemStack itemStack = crushedItem.getItem();

            Set<Holder<Enchantment>> enchantments = EnchantmentHelper.getEnchantmentsForCrafting(itemStack).keySet();
            List<Holder<Enchantment>> validEnchantments = enchantments.stream()
                    .filter(e -> !e.is(EnchantmentTags.CURSE)).toList();

            if (validEnchantments.isEmpty())
            {
                if (itemStack.is(Items.BOOK)) books.add(crushedItem);
                continue;
            }

            enchantedItems.add(crushedItem);
        }

        // If there are no enchanted items, don't do anything.
        if (enchantedItems.isEmpty()) return;

        // If there are more than 1 enchanted items, break the anvil.
        if (enchantedItems.size() > 1)
        {
            breakAnvil(level, pos, state, entity, serverLevel);
            return;
        }

        ItemEntity enchantedItemEntity = enchantedItems.getFirst();
        ItemStack enchantedItem = enchantedItemEntity.getItem().copy();

        Set<Holder<Enchantment>> enchantments = EnchantmentHelper.getEnchantmentsForCrafting(enchantedItem).keySet();
        List<Holder<Enchantment>> validEnchantments = enchantments.stream()
                .filter(e -> !e.is(EnchantmentTags.CURSE)).toList();

        int bookCount = 0;
        for (ItemEntity b : books) bookCount += b.getItem().getCount();

        // If there are not enough books for the enchantments on the item, break the anvil.
        if (bookCount < validEnchantments.size())
        {
            breakAnvil(level, pos, state, entity, serverLevel);
            return;
        }

        for (Holder<Enchantment> validEnchantment : validEnchantments)
        {
            ItemEntity bookItemEntity = books.stream().filter(Entity::isAlive).findFirst().orElse(null);
            if (bookItemEntity == null) return;

            int enchantmentLevel = EnchantmentHelper.getEnchantmentsForCrafting(enchantedItem).getLevel(validEnchantment);

            if (fallDistance < enchantmentLevel)
            {
                breakAnvil(level, pos, state, entity, serverLevel);
                return;
            }

            EnchantmentHelper.updateEnchantments(enchantedItem, e -> e.removeIf(validEnchantment::equals));

            ItemStack bookStack = bookItemEntity.getItem().copy();
            bookStack.shrink(1);

            if (bookStack.isEmpty()) bookItemEntity.discard();
            else bookItemEntity.setItem(bookStack);

            ItemEntity newItemEntity = new ItemEntity(level, pos.getX() + 0.5, pos.getY() + 0.8, pos.getZ() + 0.5,
                                                      EnchantmentHelper.createBook(new EnchantmentInstance(validEnchantment, enchantmentLevel)));

            newItemEntity.setDefaultPickUpDelay();

            level.addFreshEntity(newItemEntity);
        }

        if (enchantedItem.is(Items.ENCHANTED_BOOK))
        {
            enchantedItem = enchantedItem.transmuteCopy(Items.BOOK);
        }

        enchantedItem.set(DataComponents.REPAIR_COST, 0);
        enchantedItemEntity.setPos(pos.getX() + 0.5, pos.getY() + 0.8, pos.getZ() + 0.5);

        enchantedItemEntity.setItem(enchantedItem);
    }

    private static void breakAnvil(Level level, BlockPos pos, BlockState state, FallingBlockEntity entity, ServerLevel serverLevel)
    {
        level.removeBlock(pos, false);
        entity.spawnAtLocation(serverLevel, state.getBlock());
        level.levelEvent(LevelEvent.SOUND_ANVIL_BROKEN, pos, 0);
    }
}
