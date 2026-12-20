package com.giveawayarena.scenario;

import com.giveawayarena.game.GameContext;

/** One minigame. A fresh instance is created for every round. */
public interface Scenario {
    String id();
    String displayName();
    String description();

    /** Build the arena, move players in, set up state. */
    void start(GameContext ctx);

    /** Called every server tick while the round is running. */
    void tick(GameContext ctx);

    /** Remove the arena. Called when the round is over or stopped. */
    void cleanup(GameContext ctx);
}
