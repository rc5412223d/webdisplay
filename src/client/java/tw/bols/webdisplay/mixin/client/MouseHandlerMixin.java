package tw.bols.webdisplay.mixin.client;

import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import tw.bols.webdisplay.client.input.BrowserInputBridge;

@Mixin(MouseHandler.class)
public abstract class MouseHandlerMixin {
    @Inject(method = "onScroll", at = @At("HEAD"), cancellable = true)
    private void webdisplay$forwardScroll(long handle, double horizontalAmount,
                                          double verticalAmount, CallbackInfo ci) {
        if (BrowserInputBridge.handleScroll(horizontalAmount, verticalAmount)) {
            ci.cancel();
        }
    }
}
