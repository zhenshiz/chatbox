package com.zhenshiz.chatbox.mixin.client;

@org.spongepowered.asm.mixin.Mixin(net.minecraft.server.packs.repository.BuiltInPackSource.class)
public class BuiltInPackSourceMixin {

    //? fabric {
    @org.spongepowered.asm.mixin.injection.Inject(method = "loadPacks",
            at = @org.spongepowered.asm.mixin.injection.At(value = "RETURN"))
    public void loadPacks(java.util.function.Consumer<net.minecraft.server.packs.repository.Pack> consumer,
                          org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        if ((Object) this instanceof net.minecraft.client.resources.ClientPackSource)
            com.zhenshiz.chatbox.editor.EditorPreviewPack.register(consumer);
    }//?}
}
