package io.github.viimeinen1.ainventory.Sound;

import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.sound.Sound.Source;
import org.bukkit.Sound;
import org.jetbrains.annotations.NotNull;

/**
 * Sounds with a builder for volume and pitch.
 * <pre>
 *  Sounds.sound(Sound.BLOCK_ANVIL_USE).volume(0.5f).pitch(1.2f).play(player);
 * </pre>
 * Premade sounds for menus:
 * <pre>
 *  Sounds.click().play(player);
 * </pre>
 */
public class Sounds {

    /**
     * Sounds
     */
    public Sounds() {}

    /**
     * Sound with volume and pitch of 1.
     *
     * @param sound sound
     * @return new sound builder
     */
    public static Builder sound(@NotNull Sound sound) {
        return new Builder(sound);
    }

    /**
     * Clicking a button.
     *
     * @return new sound builder
     */
    public static Builder click() {
        return sound(Sound.UI_BUTTON_CLICK).volume(0.55f).pitch(1.25f);
    }

    /**
     * Opening a menu.
     *
     * @return new sound builder
     */
    public static Builder open() {
        return sound(Sound.BLOCK_CHEST_OPEN).volume(0.4f).pitch(1.2f);
    }

    /**
     * Closing a menu.
     *
     * @return new sound builder
     */
    public static Builder close() {
        return sound(Sound.BLOCK_CHEST_CLOSE).volume(0.35f).pitch(1.15f);
    }

    /**
     * Something went through, like a purchase.
     *
     * @return new sound builder
     */
    public static Builder success() {
        return sound(Sound.ENTITY_PLAYER_LEVELUP).volume(0.4f).pitch(1.7f);
    }

    /**
     * Something was refused, like a purchase without enough money.
     *
     * @return new sound builder
     */
    public static Builder fail() {
        return sound(Sound.ENTITY_VILLAGER_NO).volume(0.65f);
    }

    /**
     * Something was cancelled or needs attention.
     *
     * @return new sound builder
     */
    public static Builder warn() {
        return sound(Sound.BLOCK_NOTE_BLOCK_BASS).volume(0.65f).pitch(0.75f);
    }

    /**
     * Tick of a countdown.
     *
     * @return new sound builder
     */
    public static Builder tick() {
        return sound(Sound.BLOCK_NOTE_BLOCK_PLING).volume(0.5f).pitch(1.45f);
    }

    /**
     * Item placed to a slot or taken from one.
     *
     * @return new sound builder
     */
    public static Builder item() {
        return sound(Sound.ENTITY_ITEM_PICKUP).volume(0.4f).pitch(1.35f);
    }

    /**
     * Accepting, like a trade or a request.
     *
     * @return new sound builder
     */
    public static Builder accept() {
        return sound(Sound.BLOCK_NOTE_BLOCK_CHIME).volume(0.65f).pitch(1.25f);
    }

    /**
     * Builder for a sound
     */
    public static class Builder {

        private final Sound sound;
        private float volume = 1f;
        private float pitch = 1f;

        private Builder(Sound sound) {
            this.sound = sound;
        }

        /**
         * Set volume of the sound.
         *
         * @param volume volume
         * @return this builder
         */
        public Builder volume(float volume) {
            this.volume = volume;
            return this;
        }

        /**
         * Set pitch of the sound.
         *
         * @param pitch pitch
         * @return this builder
         */
        public Builder pitch(float pitch) {
            this.pitch = pitch;
            return this;
        }

        /**
         * Play the sound to an audience.
         *
         * @param audience who hears the sound, like a player
         */
        public void play(@NotNull Audience audience) {
            audience.playSound(net.kyori.adventure.sound.Sound.sound(this.sound, Source.MASTER, this.volume, this.pitch));
        }
    }
}
