package com.noirm.client.ink;

import com.noirm.vfx.ink.InkLook;

/** What each {@link InkLook} is drawn as: its stuff and its five colours (docs/WAVE_CHAKRA_LOOKS.md). */
public final class InkLooks {
    static final InkTones BONE = new InkTones(0xFFFFFF, 0xFFF9E8, 0xEFE3C8, 0xC2AE8C, 0x1A120C), EYES = new InkTones(0xFFFFFF, 0xFFF7A0, 0xFFE040, 0xE09010, 0x100804),
            RED_EYES = new InkTones(0xFFFFFF, 0xFFB0A0, 0xFF3020, 0xA00808, 0x100404);
    static final InkTones SMOKE = new InkTones(0xFF9A3A, 0x9A918B, 0x6E6562, 0x453D3E, 0x120E0F), GREY = new InkTones(0xE4DED2, 0xCFC6B6, 0xA39884, 0x6E6353, 0x2B241B),
            STEAM = new InkTones(0xFFFFFF, 0xF6F9FA, 0xD3DEE3, 0x9DB0BA, 0x47565F), FOAM = new InkTones(0xFFFFFF, 0xFFFFFF, 0xCFF1FB, 0x7FC4E6, 0x1B4C78);

    private static final InkTones[] TONES = new InkTones[InkLook.values().length];
    private static final int[] STUFF = new int[TONES.length];

    private InkLooks() {}

    private static void look(InkLook look, int stuff, int core, int light, int mid, int dark, int ink) {
        TONES[look.ordinal()] = new InkTones(core, light, mid, dark, ink);
        STUFF[look.ordinal()] = stuff;
    }

    static {
        look(InkLook.FIRE, InkPass.FIRE, 0xFFF6C0, 0xFFC12C, 0xFF6810, 0xB81C08, 0x2C0603);
        look(InkLook.BLUE_FIRE, InkPass.FIRE, 0xF4FFFF, 0x8CE8FF, 0x2C96FF, 0x143CB0, 0x050F38);
        look(InkLook.BLACK_FIRE, InkPass.BLACK_FIRE, 0x4C4852, 0x26232B, 0x0E0C11, 0x020203, 0x000000);
        look(InkLook.WATER, InkPass.WATER, 0xFFFFFF, 0x86DCF6, 0x2E92DE, 0x0F4198, 0x05204C);
        look(InkLook.LIGHTNING, InkPass.LIGHTNING, 0xFFFFFF, 0xD2F4FF, 0x4CB2FF, 0x1A3EBC, 0x0B1A5C);
        look(InkLook.BLACK_LIGHTNING, InkPass.LIGHTNING, 0x1A1420, 0x0A080C, 0x000000, 0x000000, 0xD8D0E8);
        look(InkLook.PURPLE_LIGHTNING, InkPass.LIGHTNING, 0xFFFFFF, 0xEBD2FF, 0xA050FF, 0x4A18A8, 0x1C0848);
        look(InkLook.RED_LIGHTNING, InkPass.LIGHTNING, 0xFFFFFF, 0xFFD0C8, 0xFF3828, 0x9C0A10, 0x380408);
        look(InkLook.WIND, InkPass.WIND, 0xFFFFFF, 0xE2F6F0, 0xA8D2CC, 0x6C9C9A, 0x2A4848);
        look(InkLook.EARTH, InkPass.STONE, 0xD9BC92, 0xA9845C, 0x7C5A3C, 0x4B3524, 0x1B110A);
        look(InkLook.MUD, InkPass.MUD, 0xD8C39C, 0x7A5C3C, 0x553D27, 0x33241A, 0x150D07);
        look(InkLook.ICE, InkPass.ICE, 0xFFFFFF, 0xCDF3FF, 0x82CCF2, 0x3C80C4, 0x123664);
        look(InkLook.LAVA, InkPass.LAVA, 0xFFF9B4, 0xFFB222, 0xF24A0E, 0x3C1C16, 0x140403);
        look(InkLook.STORM, InkPass.LIGHTNING, 0xFFFFFF, 0xC4F6FF, 0x28C2F0, 0x1452A8, 0x07204E);
        look(InkLook.BOIL, InkPass.SMOKE, 0xFFFFFF, 0xFAF7F3, 0xDFD8D2, 0xAEA29D, 0x55484A);
        look(InkLook.EXPLOSION, InkPass.FIRE, 0xFFFFF0, 0xFFE468, 0xFF9414, 0xC23A08, 0x2E0A02);
        look(InkLook.SCORCH, InkPass.FIRE, 0xFFFFE6, 0xFFDF62, 0xFF8A18, 0xD03E08, 0x3A1003);
        look(InkLook.DUST, InkPass.PLAIN, 0xFFFFFF, 0xFFFFFF, 0xEDF6FF, 0xB9D2E6, 0x7C98B0);
        look(InkLook.IRON_SAND, InkPass.SAND, 0x9A97B4, 0x4C4A5E, 0x2A2834, 0x121118, 0x050508);
        look(InkLook.GOLD, InkPass.SAND, 0xFFFBD0, 0xFFDC5A, 0xDCA022, 0x8E5C10, 0x3A2204);
        look(InkLook.SAND, InkPass.SAND, 0xFFF0CC, 0xEACD96, 0xC8A468, 0x8F6E40, 0x3C2A14);
        look(InkLook.WOOD, InkPass.WOOD, 0x7FA046, 0xA88A5E, 0x77583A, 0x44301F, 0x180F08);
        look(InkLook.SHADOW, InkPass.SHADOW, 0x2A2632, 0x1C1922, 0x14121A, 0x050407, 0x000000);
        look(InkLook.YIN, InkPass.FIRE, 0xF2DCFF, 0xB478FF, 0x6A24D8, 0x2A0A68, 0x0D0224);
        look(InkLook.YANG, InkPass.CHAKRA, 0xFFFFF4, 0xFFF0A0, 0xFFC93C, 0xC07A10, 0x4A2A04);
        look(InkLook.YIN_YANG, InkPass.SHADOW, 0x2A2A30, 0x18181C, 0xF4F4FF, 0x030304, 0xF4F4FF);
        look(InkLook.CHAKRA, InkPass.CHAKRA, 0xFFFFFF, 0xC4ECFF, 0x55B4FF, 0x1F60D2, 0x0B2662);
        look(InkLook.SMOKE, InkPass.SMOKE, 0xFF9A3A, 0x8E8580, 0x655C5A, 0x3E3738, 0x120E0F);
        look(InkLook.STEAM, InkPass.SMOKE, 0xFFFFFF, 0xF6F9FA, 0xD3DEE3, 0x9DB0BA, 0x47565F);
        look(InkLook.ACID, InkPass.SMOKE, 0xFDFFE0, 0xE4EFA6, 0xB4C466, 0x768336, 0x2E3414);
        look(InkLook.BARRIER, InkPass.CHAKRA, 0xFFF0EA, 0xFFA890, 0xF2402C, 0xA01418, 0x42040A);
        look(InkLook.VIOLET, InkPass.CHAKRA, 0xFBF0FF, 0xDCA8FF, 0x9A48F0, 0x4C1C9C, 0x1E0848);
        look(InkLook.CHAINS, InkPass.METAL, 0xFFFDE8, 0xFFE28A, 0xE0A63A, 0x8A5516, 0x2C1604);
        look(InkLook.BUGS, InkPass.SAND, 0x6A5A48, 0x3A3028, 0x1E1814, 0x0C0908, 0x040303);
        look(InkLook.BEES, InkPass.SAND, 0xFFF4B0, 0xF6C22A, 0xB47A10, 0x2A1C08, 0x100A02);
        look(InkLook.FLESH, InkPass.MUD, 0xFFE0DC, 0xE68A8C, 0xB84A56, 0x702032, 0x2A0810);
        look(InkLook.OIL, InkPass.WATER, 0xFFF6D0, 0xE8B84C, 0xA8741C, 0x5E3A0C, 0x241402);
        look(InkLook.HAIR, InkPass.WOOD, 0xF4F0EA, 0xD8D2CA, 0xA49C94, 0x5E5854, 0x1C181A);
        look(InkLook.BONE, InkPass.PLAIN, 0xFFFFFF, 0xFFF9E8, 0xEFE3C8, 0xC2AE8C, 0x1A120C);
        look(InkLook.WRITING, InkPass.SHADOW, 0x120C16, 0x120C16, 0x0A0610, 0x040206, 0x000000);
        look(InkLook.POISON, InkPass.SMOKE, 0xE8B4FF, 0xA068C0, 0x6C3A90, 0x3A1C54, 0x17081F);
        look(InkLook.HEAL, InkPass.CHAKRA, 0xF6FFF4, 0xBFFFC4, 0x5CE58A, 0x1C9A5C, 0x0A3E28);
        look(InkLook.CLAY, InkPass.MUD, 0xFFFFFF, 0xF7F4EC, 0xDCD6C8, 0xA39C8C, 0x3A352C);
        look(InkLook.BLOOD, InkPass.WATER, 0xFF9A8C, 0xD6281E, 0x9C0E12, 0x4C0408, 0x1E0204);
        look(InkLook.LEAVES, InkPass.WOOD, 0xA8D858, 0x7CB43E, 0x4C8430, 0x2A5220, 0x0E1F0A);
        look(InkLook.HAZE, InkPass.WIND, 0xFFFFFF, 0xF6F6F6, 0xD2D6DA, 0xA0A8AE, 0x585F66);
        look(InkLook.WHITE, InkPass.PLAIN, 0xFFFFFF, 0xFFFFFF, 0xF2F6FF, 0xCAD6EA, 0x5A6A84);
        look(InkLook.COLOR, InkPass.CHAKRA, 0xFFFFFF, 0xC4ECFF, 0x55B4FF, 0x1F60D2, 0x0B2662);
        look(InkLook.BEAST, InkPass.CHAKRA, 0xFFFFFF, 0xF0A0FF, 0x8A2A9C, 0x1A0420, 0x000000);
    }

    /** Smoke of one colour. */
    static InkTones smoke(int c) {
        return new InkTones(com.noirm.client.vfx.Chakra.lerp(c, 0xFFFFFF, 0.5f), com.noirm.client.vfx.Chakra.lerp(c, 0xFFFFFF, 0.3f), com.noirm.client.vfx.Chakra.lerp(c, 0xFFFFFF, 0.02f),
                com.noirm.client.vfx.Chakra.lerp(c, 0x100C14, 0.38f), com.noirm.client.vfx.Chakra.lerp(c, 0x08060A, 0.78f));
    }

    public static InkTones tones(InkLook look) {
        return TONES[look.ordinal()];
    }

    public static int stuff(InkLook look) {
        return STUFF[look.ordinal()];
    }
}
