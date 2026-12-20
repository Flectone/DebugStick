package net.flectone.debugstick.common;

import org.jspecify.annotations.NullMarked;

/**
 * Strongly-typed Hytale server versions supported by DebugStick.
 */
@NullMarked
public enum HytaleVersion implements GameVersion {

    V_0_8_1("0.8.1", 1),
    V_0_8_3("0.8.3", 1);

    private final String releaseName;
    private final int protocolVersion;

    HytaleVersion(String releaseName, int protocolVersion) {
        this.releaseName = releaseName;
        this.protocolVersion = protocolVersion;
    }

    @Override
    public String releaseName() {
        return releaseName;
    }

    @Override
    public int protocolVersion() {
        return protocolVersion;
    }

}
