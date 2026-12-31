package com.ylkkx.jeiknowledge.network;

import com.ylkkx.jeiknowledge.JeiAdvancement;
import com.ylkkx.jeiknowledge.data.KnowledgeData;

import io.netty.buffer.ByteBuf;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fml.common.network.ByteBufUtils;
import net.minecraftforge.fml.common.network.NetworkRegistry;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import net.minecraftforge.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import net.minecraftforge.fml.relauncher.Side;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.util.Collection;
import java.util.HashSet;
import java.util.Set;

public final class PacketHandler {

    private static final Logger LOGGER = LogManager.getLogger(JeiAdvancement.MODID);

    private static final int ID_UNLOCK = 0;
    private static final int ID_DICTIONARY = 1;
    private static final int ID_SNAPSHOT = 2;
    private static final int ID_DELTA = 3;
    private static final int ID_HINT = 4;

    private static final int MAX_UIDS_PER_PACKET = 65536;

    private static SimpleNetworkWrapper wrapper;

    private PacketHandler() {
    }

    public static void init() {
        wrapper = NetworkRegistry.INSTANCE.newSimpleChannel(JeiAdvancement.MODID);
        wrapper.registerMessage(UnlockKnowledgeHandler.class, UnlockKnowledgePacket.class,
                ID_UNLOCK, Side.SERVER);
        wrapper.registerMessage(KnowledgeDictionaryHandler.class, KnowledgeDictionaryPacket.class,
                ID_DICTIONARY, Side.CLIENT);
        wrapper.registerMessage(KnowledgeSnapshotHandler.class, KnowledgeSnapshotPacket.class,
                ID_SNAPSHOT, Side.CLIENT);
        wrapper.registerMessage(KnowledgeDeltaHandler.class, KnowledgeDeltaPacket.class,
                ID_DELTA, Side.CLIENT);
        wrapper.registerMessage(LearnHintHandler.class, LearnHintPacket.class,
                ID_HINT, Side.CLIENT);
        LOGGER.info("[JEI Advancement] Network channel initialized.");
    }

    public static SimpleNetworkWrapper getWrapper() {
        return wrapper;
    }

    public static void requestUnlock(Collection<String> uids) {
        if (wrapper == null || uids == null || uids.isEmpty()) {
            return;
        }
        wrapper.sendToServer(new UnlockKnowledgePacket(uids));
    }

    public static void sendLearnHints(EntityPlayerMP player, ItemStack[] stacks) {
        if (wrapper == null || player == null || stacks == null || stacks.length == 0) {
            return;
        }
        wrapper.sendTo(new LearnHintPacket(stacks), player);
    }

    public static class KnowledgeDictionaryPacket implements IMessage {

        private int sessionId;
        private int total;
        private int index;
        private int[] ids = new int[0];
        private String[] uids = new String[0];
        private boolean last;

        public KnowledgeDictionaryPacket() {
        }

        public KnowledgeDictionaryPacket(int sessionId, int total, int index,
                                         int[] ids, String[] uids, int from, int to, boolean last) {
            this.sessionId = sessionId;
            this.total = total;
            this.index = index;
            this.last = last;
            int length = Math.max(0, to - from);
            this.ids = new int[length];
            this.uids = new String[length];
            for (int i = 0; i < length; i++) {
                this.ids[i] = ids[from + i];
                this.uids[i] = uids[from + i];
            }
        }

        public int getSessionId() {
            return sessionId;
        }

        public int getTotal() {
            return total;
        }

        public int getIndex() {
            return index;
        }

        public int[] getIds() {
            return ids;
        }

        public String[] getUids() {
            return uids;
        }

        public boolean isLast() {
            return last;
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            this.sessionId = buf.readInt();
            this.total = buf.readInt();
            this.index = buf.readInt();
            int count = buf.readInt();
            if (count < 0 || count > IdCodec.MAX_IDS_PER_PACKET) {
                throw new IllegalArgumentException("Illegal dictionary size: " + count);
            }
            this.ids = new int[count];
            this.uids = new String[count];
            for (int i = 0; i < count; i++) {
                this.ids[i] = IdCodec.readVarInt(buf);
                this.uids[i] = ByteBufUtils.readUTF8String(buf);
            }
            this.last = buf.readBoolean();
        }

        @Override
        public void toBytes(ByteBuf buf) {
            buf.writeInt(sessionId);
            buf.writeInt(total);
            buf.writeInt(index);
            buf.writeInt(ids.length);
            for (int i = 0; i < ids.length; i++) {
                IdCodec.writeVarInt(buf, ids[i]);
                ByteBufUtils.writeUTF8String(buf, uids[i] == null ? "" : uids[i]);
            }
            buf.writeBoolean(last);
        }
    }

    public static class KnowledgeSnapshotPacket implements IMessage {

        private int sessionId;
        private int total;
        private int index;
        private int count;
        private byte[] payload = new byte[0];
        private boolean last;

        public KnowledgeSnapshotPacket() {
        }

        public KnowledgeSnapshotPacket(int sessionId, int total, int index, int count,
                                       byte[] payload, boolean last) {
            this.sessionId = sessionId;
            this.total = total;
            this.index = index;
            this.count = count;
            this.payload = payload == null ? new byte[0] : payload;
            this.last = last;
        }

        public int getSessionId() {
            return sessionId;
        }

        public int getTotal() {
            return total;
        }

        public int getIndex() {
            return index;
        }

        public int getCount() {
            return count;
        }

        public byte[] getPayload() {
            return payload;
        }

        public boolean isLast() {
            return last;
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            this.sessionId = buf.readInt();
            this.total = buf.readInt();
            this.index = buf.readInt();
            this.count = buf.readInt();
            if (this.count < 0 || this.count > IdCodec.MAX_IDS_PER_PACKET) {
                throw new IllegalArgumentException("Illegal snapshot size: " + this.count);
            }
            int length = buf.readInt();
            if (length < 0 || length > buf.readableBytes()) {
                throw new IllegalArgumentException("Illegal snapshot payload length: " + length);
            }
            this.payload = new byte[length];
            buf.readBytes(this.payload);
            this.last = buf.readBoolean();
        }

        @Override
        public void toBytes(ByteBuf buf) {
            buf.writeInt(sessionId);
            buf.writeInt(total);
            buf.writeInt(index);
            buf.writeInt(count);
            buf.writeInt(payload.length);
            buf.writeBytes(payload);
            buf.writeBoolean(last);
        }
    }

    public static class KnowledgeDeltaPacket implements IMessage {

        private int count;
        private byte[] payload = new byte[0];
        private int[] pairIds = new int[0];
        private String[] pairUids = new String[0];

        public KnowledgeDeltaPacket() {
        }

        public KnowledgeDeltaPacket(int count, byte[] payload, int pairCount,
                                    int[] pairIds, String[] pairUids, int from, int to) {
            this.count = count;
            this.payload = payload == null ? new byte[0] : payload;
            int length = Math.max(0, to - from);
            this.pairIds = new int[length];
            this.pairUids = new String[length];
            for (int i = 0; i < length; i++) {
                this.pairIds[i] = pairIds[from + i];
                this.pairUids[i] = pairUids[from + i];
            }
        }

        public int getCount() {
            return count;
        }

        public byte[] getPayload() {
            return payload;
        }

        public int[] getPairIds() {
            return pairIds;
        }

        public String[] getPairUids() {
            return pairUids;
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            this.count = buf.readInt();
            if (this.count < 0 || this.count > IdCodec.MAX_IDS_PER_PACKET) {
                throw new IllegalArgumentException("Illegal delta size: " + this.count);
            }
            int length = buf.readInt();
            if (length < 0 || length > buf.readableBytes()) {
                throw new IllegalArgumentException("Illegal delta payload length: " + length);
            }
            this.payload = new byte[length];
            buf.readBytes(this.payload);
            int pairs = buf.readInt();
            if (pairs < 0 || pairs > IdCodec.MAX_IDS_PER_PACKET) {
                throw new IllegalArgumentException("Illegal delta dictionary size: " + pairs);
            }
            this.pairIds = new int[pairs];
            this.pairUids = new String[pairs];
            for (int i = 0; i < pairs; i++) {
                this.pairIds[i] = IdCodec.readVarInt(buf);
                this.pairUids[i] = ByteBufUtils.readUTF8String(buf);
            }
        }

        @Override
        public void toBytes(ByteBuf buf) {
            buf.writeInt(count);
            buf.writeInt(payload.length);
            buf.writeBytes(payload);
            buf.writeInt(pairIds.length);
            for (int i = 0; i < pairIds.length; i++) {
                IdCodec.writeVarInt(buf, pairIds[i]);
                ByteBufUtils.writeUTF8String(buf, pairUids[i] == null ? "" : pairUids[i]);
            }
        }
    }

    public static class UnlockKnowledgePacket implements IMessage {

        private String[] uids = new String[0];

        public UnlockKnowledgePacket() {
        }

        public UnlockKnowledgePacket(Collection<String> uids) {
            this.uids = uids == null ? new String[0] : uids.toArray(new String[0]);
        }

        public String[] getUids() {
            return uids;
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            int count = buf.readInt();
            if (count < 0 || count > MAX_UIDS_PER_PACKET) {
                throw new IllegalArgumentException("Illegal uid count: " + count);
            }
            this.uids = new String[count];
            for (int i = 0; i < count; i++) {
                this.uids[i] = ByteBufUtils.readUTF8String(buf);
            }
        }

        @Override
        public void toBytes(ByteBuf buf) {
            buf.writeInt(uids.length);
            for (String uid : uids) {
                ByteBufUtils.writeUTF8String(buf, uid == null ? "" : uid);
            }
        }
    }

    public static class LearnHintPacket implements IMessage {

        private static final int MAX_STACKS = 64;

        private ItemStack[] stacks = new ItemStack[0];

        public LearnHintPacket() {
        }

        public LearnHintPacket(ItemStack[] stacks) {
            this.stacks = stacks == null ? new ItemStack[0] : stacks;
        }

        public ItemStack[] getStacks() {
            return stacks;
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            int count = buf.readInt();
            if (count < 0 || count > MAX_STACKS) {
                throw new IllegalArgumentException("Illegal stack count: " + count);
            }
            this.stacks = new ItemStack[count];
            for (int i = 0; i < count; i++) {
                this.stacks[i] = ByteBufUtils.readItemStack(buf);
            }
        }

        @Override
        public void toBytes(ByteBuf buf) {
            buf.writeInt(stacks.length);
            for (ItemStack stack : stacks) {
                ByteBufUtils.writeItemStack(buf, stack == null ? ItemStack.EMPTY : stack);
            }
        }
    }

    public static class LearnHintHandler implements IMessageHandler<LearnHintPacket, IMessage> {

        @Override
        public IMessage onMessage(LearnHintPacket message, MessageContext ctx) {
            if (ctx.side != Side.CLIENT) {
                return null;
            }
            try {
                com.ylkkx.jeiknowledge.client.ClientPacketBridge.applyHints(message.getStacks());
            } catch (Throwable t) {

                LOGGER.debug("[JEI Advancement] Dropped learn hints: {}", t.toString());
            }
            return null;
        }
    }

    public static class UnlockKnowledgeHandler implements IMessageHandler<UnlockKnowledgePacket, IMessage> {

        @Override
        public IMessage onMessage(UnlockKnowledgePacket message, MessageContext ctx) {
            if (ctx.side != Side.SERVER || message.uids.length == 0) {
                return null;
            }
            final EntityPlayerMP player = ctx.getServerHandler().player;
            final Set<String> uids = new HashSet<>();
            for (String uid : message.uids) {
                if (uid != null && !uid.isEmpty()) {
                    uids.add(uid);
                }
            }
            player.server.addScheduledTask(() -> {
                int added = KnowledgeData.unlock(player, uids);
                LOGGER.debug("[JEI Advancement] Server stored {} new entr(ies) for {} (reported {})",
                        added, player.getName(), uids.size());
            });
            return null;
        }
    }

    public static class KnowledgeDictionaryHandler
            implements IMessageHandler<KnowledgeDictionaryPacket, IMessage> {

        @Override
        public IMessage onMessage(KnowledgeDictionaryPacket message, MessageContext ctx) {
            if (ctx.side != Side.CLIENT) {
                return null;
            }
            KnowledgeSyncClient.onDictionary(message.getSessionId(), message.getTotal(),
                    message.getIndex(), message.getIds(), message.getUids(), message.isLast());
            return null;
        }
    }

    public static class KnowledgeSnapshotHandler
            implements IMessageHandler<KnowledgeSnapshotPacket, IMessage> {

        @Override
        public IMessage onMessage(KnowledgeSnapshotPacket message, MessageContext ctx) {
            if (ctx.side != Side.CLIENT) {
                return null;
            }
            KnowledgeSyncClient.onSnapshot(message.getSessionId(), message.getTotal(),
                    message.getIndex(), message.getCount(), message.getPayload(), message.isLast());
            return null;
        }
    }

    public static class KnowledgeDeltaHandler implements IMessageHandler<KnowledgeDeltaPacket, IMessage> {

        @Override
        public IMessage onMessage(KnowledgeDeltaPacket message, MessageContext ctx) {
            if (ctx.side != Side.CLIENT) {
                return null;
            }
            KnowledgeSyncClient.onDelta(message.getCount(), message.getPayload(),
                    message.getPairIds(), message.getPairUids());
            return null;
        }
    }
}
