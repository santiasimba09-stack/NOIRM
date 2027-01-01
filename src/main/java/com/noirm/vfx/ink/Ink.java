package com.noirm.vfx.ink;

import com.noirm.network.NoirmNetwork;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * Asks for a drawn jutsu from either side: {@code Ink.of(InkKind.BLAST, InkLook.FIRE).at(where).size(3).send(level)}. On the server it
 * goes to everyone who could see it, on the client it starts at once. With a {@link #key} the same one is moved and kept going instead of
 * starting another.
 */
public final class Ink {
    /** How far away a small one is still sent, in blocks; big ones farther. */
    private static final double NEAR = 72, FAR = 260;

    public InkKind kind;
    public InkLook look;
    public Vec3 at = Vec3.ZERO, to = Vec3.ZERO;
    public float size = 1, wide = 1, power = 0;
    public int life = 20, on = -1, key, edge, seed;
    /** Whose jutsu this belongs to (entity id + 1; 0: nobody's), so that it goes when that jutsu is cut off. */
    public int by;
    /** Whose jutsu is being played out on the server right now ({@code jutsu/JutsuMeeting}). */
    public static Entity caster;

    private Ink() {}

    public static Ink of(InkKind kind, InkLook look) {
        Ink i = new Ink();
        i.kind = kind;
        i.look = look;
        i.seed = java.util.concurrent.ThreadLocalRandom.current().nextInt(1, 30000);
        return i;
    }

    public Ink at(Vec3 at) {
        this.at = at;
        if (to == Vec3.ZERO) {
            to = at;
        }
        return this;
    }

    public Ink to(Vec3 to) {
        this.to = to;
        return this;
    }

    /** {@code to} as a way from {@code at}. */
    public Ink along(Vec3 way) {
        this.to = at.add(way);
        return this;
    }

    public Ink size(double size) {
        this.size = (float) size;
        return this;
    }

    public Ink wide(double wide) {
        this.wide = (float) wide;
        return this;
    }

    public Ink life(int ticks) {
        this.life = ticks;
        return this;
    }

    /** It goes with this body: {@code at} and {@code to} are measured from its feet. */
    public Ink on(Entity body) {
        this.on = body.getId();
        return this;
    }

    /** One of the caster's that is sent again and again: {@code which} tells several of one caster apart. */
    public Ink key(Entity caster, int which) {
        this.key = caster.getId() * 64 + (which & 31) + 1;
        return this;
    }

    /** Everything {@code caster} has in the air with a key of its own stops here and now: their jutsu was met or cut off. */
    public static void cutOff(Entity caster) {
        Ink i = of(InkKind.FLASH, InkLook.WHITE).at(caster.position());
        i.life = 0;
        i.key = caster.getId() * 64 + 1;
        i.by = caster.getId() + 1;
        i.send(caster.level());
    }

    /** The same with a number of its own. */
    public Ink key(int which) {
        this.key = which;
        return this;
    }

    /** For callers that don't know whose it is: one like it close by is kept going (a stream, a whirl), or this one is left out (a burst). */
    public Ink near() {
        this.key = -1;
        return this;
    }

    /** Things that go on for as long as they are asked for; the others happen once. */
    public static boolean goesOn(InkKind kind) {
        return switch (kind) {
            case CUBE, CONE, PANE, FIST, BIRD, JET, BEAM, WHIRL, AURA, HOOP, DOME, BALL, POOL, FLAMES, FLAME_ROW, ARM, GATHER, SHADOW, SEAL, LINES_ROUND, LINES_UP, SURGE, STAR, SLICES, HOUND, SPEAR, ENCASE, COIL, SUN, THUNDERHEAD, MASS, EFFIGY, SPIDER, ROOT, RIBS, HAND, CHAIN, FRAME, GRIP, BARRIER, MARK, ORBS, RASENGAN, CORKSCREW, WINGS, FAN, GULLET, MIRE, COAT, CLASH, NECK, ECLIPSE, VEIL -> true;
            default -> false;
        };
    }

    /** A colour for its edges (a master's own chakra; 0: none). */
    public Ink edge(int colour) {
        this.edge = colour;
        return this;
    }

    /** One more number some kinds read (0-1 mostly). */
    public Ink power(double power) {
        this.power = (float) power;
        return this;
    }

    public Ink seed(int seed) {
        this.seed = seed & 0x7FFF;
        return this;
    }

    public void send(Level level) {
        if (!(level instanceof ServerLevel server)) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.noirm.client.ink.InkWorld.start(this));
            return;
        }
        Vec3 where = at;
        if (on >= 0) {
            Entity body = server.getEntity(on);
            where = body == null ? at : body.position();
        }
        by = caster == null || life <= 0 ? by : caster.getId() + 1;
        double reach = Math.min(FAR, NEAR + 12 * Math.max(size, wide));
        for (ServerPlayer player : server.players()) {
            if (player.position().distanceToSqr(where) < reach * reach) {
                NoirmNetwork.sendToPlayer(player, this);
            }
        }
    }

    public static void encode(Ink i, FriendlyByteBuf buf) {
        buf.writeByte(i.kind.ordinal());
        buf.writeByte(i.look.ordinal());
        buf.writeDouble(i.at.x);
        buf.writeDouble(i.at.y);
        buf.writeDouble(i.at.z);
        buf.writeFloat((float) (i.to.x - i.at.x));
        buf.writeFloat((float) (i.to.y - i.at.y));
        buf.writeFloat((float) (i.to.z - i.at.z));
        buf.writeFloat(i.size);
        buf.writeFloat(i.wide);
        buf.writeFloat(i.power);
        buf.writeVarInt(i.life);
        buf.writeVarInt(i.on + 1);
        buf.writeVarInt(i.key);
        buf.writeInt(i.edge);
        buf.writeShort(i.seed);
        buf.writeVarInt(i.by);
    }

    public static Ink decode(FriendlyByteBuf buf) {
        Ink i = new Ink();
        InkKind[] kinds = InkKind.values();
        InkLook[] looks = InkLook.values();
        i.kind = kinds[Math.min(kinds.length - 1, buf.readUnsignedByte())];
        i.look = looks[Math.min(looks.length - 1, buf.readUnsignedByte())];
        i.at = new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble());
        i.to = i.at.add(buf.readFloat(), buf.readFloat(), buf.readFloat());
        i.size = buf.readFloat();
        i.wide = buf.readFloat();
        i.power = buf.readFloat();
        i.life = buf.readVarInt();
        i.on = buf.readVarInt() - 1;
        i.key = buf.readVarInt();
        i.edge = buf.readInt();
        i.seed = buf.readShort();
        i.by = buf.readVarInt();
        return i;
    }

    public static void handle(Ink i, Supplier<NetworkEvent.Context> context) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.noirm.client.ink.InkWorld.start(i));
        context.get().setPacketHandled(true);
    }
}
