package dev.chunkprogression.mixin;
import dev.chunkprogression.client.VanillaUi;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.advancement.AdvancementsScreen;
import net.minecraft.client.gui.screen.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AdvancementsScreen.class)
abstract class AdvancementsThemeMixin {
    @Inject(method="render",at=@At("RETURN"))
    private void progression$frame(DrawContext c,int mx,int my,float delta,CallbackInfo ci){
        var theme=VanillaUi.theme();if(theme==null)return;
        Screen s=(Screen)(Object)this;
        VanillaUi.border(c,(s.width-252)/2,(s.height-140)/2,252,140,theme,false);
    }
}
