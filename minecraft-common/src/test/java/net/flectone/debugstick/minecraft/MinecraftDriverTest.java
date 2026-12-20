package net.flectone.debugstick.minecraft;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.github.retrooper.packetevents.manager.server.ServerVersion;
import com.github.retrooper.packetevents.protocol.player.ClientVersion;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.Test;

class MinecraftDriverTest {

    @Test
    void varIntRoundTrip() {
        int[] values = {0, 1, 127, 128, 255, 16384, 2097151, Integer.MAX_VALUE, -1};
        for (int value : values) {
            ByteBuf buffer = Unpooled.buffer();
            try {
                VarIntCodec.writeVarInt(buffer, value);
                assertEquals(VarIntCodec.encodedSize(value), buffer.readableBytes());
                assertEquals(value, VarIntCodec.readVarInt(buffer));
            } finally {
                buffer.release();
            }
        }
    }

    @Test
    void mapsServerVersionEnumDirectly() {
        MinecraftVersion v1214 = MinecraftVersion.of(ServerVersion.V_1_21_4);
        assertEquals("1.21.4", v1214.releaseName());
        assertEquals(ClientVersion.V_1_21_4, v1214.clientVersion());

        MinecraftVersion v264 = MinecraftVersion.of(ServerVersion.V_26_4);
        assertEquals("26.4", v264.releaseName());
        assertEquals(ClientVersion.V_26_4, v264.clientVersion());
    }

}
