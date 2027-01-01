package dev.chunkprogression;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.*;
import net.fabricmc.fabric.api.networking.v1.*;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.ActionResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class ChunkProgression implements ModInitializer {
    public static final Logger LOG=LoggerFactory.getLogger("Chunk Progression");
    public static Progression engine;
    @Override public void onInitialize(){
        Relics.init();
        PayloadTypeRegistry.playC2S().register(Net.Action.ID,Net.Action.CODEC);
        PayloadTypeRegistry.playS2C().register(Net.Snapshot.ID,Net.Snapshot.CODEC);
        PayloadTypeRegistry.playS2C().register(Net.Notice.ID,Net.Notice.CODEC);
        ServerLifecycleEvents.SERVER_STARTED.register(server->{engine=new Progression(server);engine.start();});
        ServerLifecycleEvents.SERVER_STOPPING.register(server->{if(engine!=null){engine.save();engine=null;}});
        ServerTickEvents.END_SERVER_TICK.register(server->{if(engine!=null)engine.tick();});
        ServerPlayConnectionEvents.JOIN.register((handler,sender,server)->{if(engine!=null)engine.join(handler.player);});
        ServerPlayConnectionEvents.DISCONNECT.register((handler,server)->{if(engine!=null)engine.leave(handler.player);});
        ServerPlayNetworking.registerGlobalReceiver(Net.Action.ID,(packet,context)->context.server().execute(()->{
            if(engine!=null)engine.handle(context.player(),packet.json());
        }));
        PlayerBlockBreakEvents.BEFORE.register((world,player,pos,state,entity)->{
            if(engine==null||!(player instanceof ServerPlayerEntity sp)||!(world instanceof ServerWorld sw))return true;
            return engine.beforeBreak(sp,sw,pos,state);
        });
        AttackBlockCallback.EVENT.register((player,world,hand,pos,direction)->{
            if(engine!=null&&world instanceof ServerWorld sw&&!engine.open(sw,pos))return ActionResult.FAIL;
            return ActionResult.PASS;
        });
        UseBlockCallback.EVENT.register((player,world,hand,hit)->{
            if(engine!=null&&world instanceof ServerWorld sw&&
                (!engine.open(sw,hit.getBlockPos())||
                (player.getStackInHand(hand).getItem() instanceof net.minecraft.item.BlockItem&&!engine.open(sw,hit.getBlockPos().offset(hit.getSide())))))return ActionResult.FAIL;
            if(engine!=null&&hand==net.minecraft.util.Hand.MAIN_HAND&&player instanceof ServerPlayerEntity operator&&world instanceof ServerWorld factory&&engine.workshop(operator,factory,hit.getBlockPos()))return ActionResult.SUCCESS;
            if(engine!=null&&player instanceof ServerPlayerEntity sp&&world instanceof ServerWorld sw&&engine.interactExpedition(sp,sw,hit.getBlockPos()))return ActionResult.SUCCESS;
            return ActionResult.PASS;
        });
        AttackEntityCallback.EVENT.register((player,world,hand,entity,hit)->{
            if(engine!=null&&world instanceof ServerWorld sw&&!engine.open(sw,entity.getBlockPos()))return ActionResult.FAIL;
            return ActionResult.PASS;
        });
        CommandRegistrationCallback.EVENT.register((dispatcher,registryAccess,environment)->{
            dispatcher.register(CommandManager.literal("testmod").requires(source->source.hasPermissionLevel(2))
            .executes(context->{ServerPlayerEntity p=context.getSource().getPlayerOrThrow();if(engine!=null){engine.send(p);engine.notice(p,"admin","Панель разработчика","",0);}return 1;})
            .then(CommandManager.literal("xp").then(CommandManager.argument("amount",IntegerArgumentType.integer(1,1000000)).executes(context->{
                ServerPlayerEntity p=context.getSource().getPlayerOrThrow();if(engine!=null){engine.adminXp(p,IntegerArgumentType.getInteger(context,"amount"));}return 1;})))
            .then(CommandManager.literal("daily").executes(context->{if(engine!=null)engine.refresh(context.getSource().getPlayerOrThrow());return 1;}))
            .then(CommandManager.literal("main").executes(context->{if(engine!=null)engine.adminComplete(context.getSource().getPlayerOrThrow(),-1);return 1;}))
            .then(CommandManager.literal("mission").then(CommandManager.argument("number",IntegerArgumentType.integer(1,100)).executes(context->{
                if(engine!=null)engine.adminMainAt(context.getSource().getPlayerOrThrow(),IntegerArgumentType.getInteger(context,"number"));return 1;})))
            .then(CommandManager.literal("chunks").then(CommandManager.argument("count",IntegerArgumentType.integer(1,32)).executes(context->{
                if(engine!=null)engine.adminChunks(context.getSource().getPlayerOrThrow(),IntegerArgumentType.getInteger(context,"count"));return 1;}))));
        });
    }
}
