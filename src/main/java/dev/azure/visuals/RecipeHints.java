package dev.azure.visuals;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.tag.ItemTags;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Built-in list of the main recipes (fallback for RecipeBrowser, used by the planner). */
final class RecipeHints {
    record Recipe(Item result, Item[] grid) {
    }

    static final List<Recipe> ALL = new ArrayList<>();

    static {
        Item[] mats = {Items.OAK_PLANKS, Items.COBBLESTONE, Items.IRON_INGOT, Items.GOLD_INGOT, Items.DIAMOND};
        Item[][] tools = {
                {Items.WOODEN_PICKAXE, Items.STONE_PICKAXE, Items.IRON_PICKAXE, Items.GOLDEN_PICKAXE, Items.DIAMOND_PICKAXE},
                {Items.WOODEN_AXE, Items.STONE_AXE, Items.IRON_AXE, Items.GOLDEN_AXE, Items.DIAMOND_AXE},
                {Items.WOODEN_SHOVEL, Items.STONE_SHOVEL, Items.IRON_SHOVEL, Items.GOLDEN_SHOVEL, Items.DIAMOND_SHOVEL},
                {Items.WOODEN_HOE, Items.STONE_HOE, Items.IRON_HOE, Items.GOLDEN_HOE, Items.DIAMOND_HOE},
                {Items.WOODEN_SWORD, Items.STONE_SWORD, Items.IRON_SWORD, Items.GOLDEN_SWORD, Items.DIAMOND_SWORD}};
        String[][] shapes = {{"###", " | ", " | "}, {"## ", "#| ", " | "}, {"#", "|", "|"}, {"##", " |", " |"}, {"#", "#", "|"}};
        for (int t = 0; t < tools.length; t++) {
            for (int m = 0; m < mats.length; m++) add(tools[t][m], shapes[t], '#', mats[m], '|', Items.STICK);
        }
        Item[] armorMats = {Items.LEATHER, Items.IRON_INGOT, Items.GOLD_INGOT, Items.DIAMOND};
        Item[][] armor = {
                {Items.LEATHER_HELMET, Items.IRON_HELMET, Items.GOLDEN_HELMET, Items.DIAMOND_HELMET},
                {Items.LEATHER_CHESTPLATE, Items.IRON_CHESTPLATE, Items.GOLDEN_CHESTPLATE, Items.DIAMOND_CHESTPLATE},
                {Items.LEATHER_LEGGINGS, Items.IRON_LEGGINGS, Items.GOLDEN_LEGGINGS, Items.DIAMOND_LEGGINGS},
                {Items.LEATHER_BOOTS, Items.IRON_BOOTS, Items.GOLDEN_BOOTS, Items.DIAMOND_BOOTS}};
        String[][] armorShapes = {{"###", "# #"}, {"# #", "###", "###"}, {"###", "# #", "# #"}, {"# #", "# #"}};
        for (int t = 0; t < armor.length; t++) {
            for (int m = 0; m < armorMats.length; m++) add(armor[t][m], armorShapes[t], '#', armorMats[m]);
        }
        add(Items.CRAFTING_TABLE, new String[]{"##", "##"}, '#', Items.OAK_PLANKS);
        add(Items.FURNACE, new String[]{"###", "# #", "###"}, '#', Items.COBBLESTONE);
        add(Items.CHEST, new String[]{"###", "# #", "###"}, '#', Items.OAK_PLANKS);
        add(Items.TORCH, new String[]{"C", "|"}, 'C', Items.COAL, '|', Items.STICK);
        add(Items.BUCKET, new String[]{"# #", " # "}, '#', Items.IRON_INGOT);
        add(Items.SHIELD, new String[]{"PIP", "PPP", " P "}, 'P', Items.OAK_PLANKS, 'I', Items.IRON_INGOT);
        add(Items.BOW, new String[]{" |S", "| S", " |S"}, '|', Items.STICK, 'S', Items.STRING);
        add(Items.ARROW, new String[]{"F", "|", "T"}, 'F', Items.FLINT, '|', Items.STICK, 'T', Items.FEATHER);
        add(Items.FISHING_ROD, new String[]{"  |", " |S", "| S"}, '|', Items.STICK, 'S', Items.STRING);
        add(Items.LADDER, new String[]{"| |", "|||", "| |"}, '|', Items.STICK);
        add(Items.OAK_BOAT, new String[]{"P P", "PPP"}, 'P', Items.OAK_PLANKS);
        add(Items.HOPPER, new String[]{"I I", "ICI", " I "}, 'I', Items.IRON_INGOT, 'C', Items.CHEST);
        add(Items.PISTON, new String[]{"PPP", "CIC", "CRC"}, 'P', Items.OAK_PLANKS, 'C', Items.COBBLESTONE,
                'I', Items.IRON_INGOT, 'R', Items.REDSTONE);
        add(Items.GOLDEN_APPLE, new String[]{"GGG", "GAG", "GGG"}, 'G', Items.GOLD_INGOT, 'A', Items.APPLE);
        add(Items.ENCHANTING_TABLE, new String[]{" B ", "DOD", "OOO"}, 'B', Items.BOOK, 'D', Items.DIAMOND, 'O', Items.OBSIDIAN);
        add(Items.ANVIL, new String[]{"BBB", " I ", "III"}, 'B', Items.IRON_BLOCK, 'I', Items.IRON_INGOT);
        add(Items.BREAD, new String[]{"WWW"}, 'W', Items.WHEAT);
        add(Items.TNT, new String[]{"GSG", "SGS", "GSG"}, 'G', Items.GUNPOWDER, 'S', Items.SAND);
        add(Items.SHEARS, new String[]{" I", "I "}, 'I', Items.IRON_INGOT);
        add(Items.COMPASS, new String[]{" I ", "IRI", " I "}, 'I', Items.IRON_INGOT, 'R', Items.REDSTONE);
    }

    private static void add(Item result, String[] rows, Object... pairs) {
        Map<Character, Item> map = new HashMap<>();
        for (int i = 0; i < pairs.length; i += 2) map.put((Character) pairs[i], (Item) pairs[i + 1]);
        Item[] grid = new Item[9];
        for (int r = 0; r < rows.length; r++) {
            for (int c = 0; c < rows[r].length() && c < 3; c++) {
                char ch = rows[r].charAt(c);
                grid[r * 3 + c] = ch == ' ' ? null : map.get(ch);
            }
        }
        ALL.add(new Recipe(result, grid));
    }

    /** The old floating panel is gone: RecipeBrowser draws the recipes now. */
    static void register() {
    }

    static boolean matches(ItemStack stack, Item need) {
        return need == Items.OAK_PLANKS ? stack.isIn(ItemTags.PLANKS) : stack.isOf(need);
    }
}
