package com.noirm.creator;

import com.noirm.creator.PlayerLook.Dial;
import com.noirm.creator.PlayerLook.Slot;
import com.noirm.creator.PlayerLook.Tone;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.Base64;
import java.util.zip.Deflater;
import java.util.zip.DeflaterOutputStream;
import java.util.zip.InflaterInputStream;

/**
 * A look as a line of text to give to a friend: {@code NL1-…}. Only the look, never the clan, the gifts or the name. It says how many of
 * each thing it holds, so a code from an older NOIRM still reads after new things were added.
 */
public final class LookCode {
    public static final String START = "NL1-";
    private static final int LONGEST = 1200;

    private LookCode() {}

    public static String of(PlayerLook look) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        Deflater tight = new Deflater(Deflater.BEST_COMPRESSION, true);
        try (DataOutputStream out = new DataOutputStream(new DeflaterOutputStream(bytes, tight))) {
            out.writeByte(Slot.values().length);
            for (Slot slot : Slot.values()) {
                out.writeByte(look.get(slot));
            }
            out.writeByte(Tone.values().length);
            for (Tone tone : Tone.values()) {
                int c = look.color(tone);
                out.writeByte(c >> 16);
                out.writeShort(c);
            }
            out.writeByte(Dial.values().length);
            for (Dial dial : Dial.values()) {
                out.writeByte(dial.chosen() ? look.dial(dial) : 0); // what training grew is yours alone
            }
            long mirrored = 0;
            for (Slot slot : Slot.values()) {
                mirrored |= look.mirrored(slot) ? 1L << slot.ordinal() : 0;
            }
            out.writeLong(mirrored);
            out.writeShort(Math.round(look.height() * 1000f));
        } catch (IOException e) {
            throw new IllegalStateException(e);
        } finally {
            tight.end();
        }
        return START + Base64.getUrlEncoder().withoutPadding().encodeToString(bytes.toByteArray());
    }

    /** The look of a code, or null when it isn't one. */
    public static PlayerLook read(String code) {
        String text = code == null ? "" : code.strip();
        if (!text.startsWith(START) || text.length() > LONGEST) {
            return null;
        }
        PlayerLook look = new PlayerLook();
        try (DataInputStream in = new DataInputStream(new InflaterInputStream(new ByteArrayInputStream(Base64.getUrlDecoder().decode(text.substring(START.length()))),
                new java.util.zip.Inflater(true)))) {
            int n = in.readUnsignedByte();
            for (int i = 0; i < n; i++) {
                int value = in.readUnsignedByte();
                if (i < Slot.values().length && value < Slot.values()[i].size()) {
                    look.set(Slot.values()[i], value);
                }
            }
            n = in.readUnsignedByte();
            for (int i = 0; i < n; i++) {
                int c = in.readUnsignedByte() << 16 | in.readUnsignedShort();
                if (i < Tone.values().length) {
                    look.setColor(Tone.values()[i], c);
                }
            }
            n = in.readUnsignedByte();
            for (int i = 0; i < n; i++) {
                int value = in.readByte();
                if (i < Dial.values().length) {
                    look.setDial(Dial.values()[i], value);
                }
            }
            long mirrored = in.readLong();
            for (Slot slot : Slot.values()) {
                look.setMirrored(slot, (mirrored >> slot.ordinal() & 1) != 0);
            }
            return look.setHeight(in.readUnsignedShort() / 1000f);
        } catch (IOException | IllegalArgumentException e) {
            return null;
        }
    }
}
