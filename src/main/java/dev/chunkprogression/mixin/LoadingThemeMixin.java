package dev.chunkprogression.mixin;
import dev.chunkprogression.client.*;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.world.LevelLoadingScreen;
import net.minecraft.server.WorldGenerationProgressTracker;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(LevelLoadingScreen.class)
abstract class LoadingThemeMixin {
    @Shadow @Final private WorldGenerationProgressTracker progressProvider;
    @Inject(method="render",at=@At("HEAD"),cancellable=true)
    private void cp$draw(DrawContext c,int x,int y,float delta,CallbackInfo ci){
        if(ClientStyle.vanillaMenus()){
            ci.cancel();var screen=(LevelLoadingScreen)(Object)this;
            LoadingView.draw(c,screen.width,screen.height,Math.min(100,progressProvider.getProgressPercentage()));
        }
    }
}
