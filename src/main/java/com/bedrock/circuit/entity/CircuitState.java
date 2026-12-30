package com.bedrock.circuit.entity;

public enum CircuitState {
    SPAWNING("spawn"),
    IDLE("idle"),
    WALK("walk"),
    INVESTIGATE("walk"),
    CHASE("chase"),
    CRAWL_LOW("crawl_low"),
    CRAWL_CROUCH("crawl_crouch"),
    RAGE_START("rage_start"),
    RAGE_RUN("rage_run"),
    RAGE_BREAK("rage_break"),
    GRAB("grab"),
    PEEK("peek");

    private final String animationName;

    CircuitState(String animationName) {
        this.animationName = animationName;
    }

    public String getAnimationName() {
        return animationName;
    }
}
