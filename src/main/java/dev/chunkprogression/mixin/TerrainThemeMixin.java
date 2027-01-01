package dev.chunkprogression.mixin;
import dev.chunkprogression.client.*;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.DownloadingTerrainScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(DownloadingTerrainScreen.class)
abstract class TerrainThemeMixin {
    @Inject(method="render",at=@At("HEAD"),cancellable=true)
    private void cp$terrain(DrawContext c,int x,int y,float delta,CallbackInfo ci){
        if(!ClientStyle.vanillaMenus())return;
        var screen=(DownloadingTerrainScreen)(Object)this;
        LoadingView.draw(c,screen.width,screen.height,-1);
        ci.cancel();
    }
}
