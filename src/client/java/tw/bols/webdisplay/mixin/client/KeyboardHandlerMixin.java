package tw.bols.webdisplay.mixin.client;

import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.PreeditEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import tw.bols.webdisplay.client.input.BrowserInputBridge;

@Mixin(KeyboardHandler.class)
public abstract class KeyboardHandlerMixin {
    @Inject(method = "keyPress", at = @At("HEAD"), cancellable = true)
    private void webdisplay$forwardKey(long handle, int action, KeyEvent event, CallbackInfo ci) {
        if (BrowserInputBridge.handleKeyPress(action, event)) {
            ci.cancel();
        }
    }

    @Inject(method = "charTyped", at = @At("HEAD"), cancellable = true)
    private void webdisplay$forwardCharacter(long handle, CharacterEvent event, CallbackInfo ci) {
        if (BrowserInputBridge.handleCharacter(event)) {
            ci.cancel();
        }
    }

    @Inject(method = "textEditing", at = @At("HEAD"), cancellable = true)
    private void webdisplay$forwardPreedit(long handle, PreeditEvent event, CallbackInfo ci) {
        if (BrowserInputBridge.handlePreedit(event)) {
            ci.cancel();
        }
    }
}
