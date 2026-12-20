package app.nora.client;

import com.hiddify.core.HiddifyCoreKt;
import com.hiddify.core.SetupOptions;

final class HiddifyBridgeNative {
    private static final int GRPC_BACKGROUND = 2;

    private HiddifyBridgeNative() {
    }

    static void setup(String path, int port) {
        HiddifyCoreKt.setup(new SetupOptions(
                path, path, path + "/temp", "127.0.0.1:" + port, "",
                false, GRPC_BACKGROUND, false, 0L, false, "1", "0.1.0"
        ));
    }

    static byte[] serverCertificate() {
        return HiddifyCoreKt.getServerPublicKey();
    }

    static void listen(Runnable onStopped) {
        HiddifyCoreKt.setCoreStoppedListener((type, message) -> onStopped.run());
    }

    static void close() {
        HiddifyCoreKt.clearCoreStoppedListener();
        try {
            HiddifyCoreKt.stop();
        } finally {
            HiddifyCoreKt.close(GRPC_BACKGROUND);
        }
    }
}
