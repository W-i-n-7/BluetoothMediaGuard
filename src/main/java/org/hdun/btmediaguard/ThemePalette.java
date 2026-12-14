package org.hdun.btmediaguard;

/** Pure palette selection based on Configuration.uiMode's night bits. */
final class ThemePalette {
    final boolean dark;
    final int background, surface, ink, muted, accent, button, buttonText;
    private ThemePalette(boolean dark, int background, int surface, int ink,
                         int muted, int accent, int button, int buttonText) {
        this.dark = dark; this.background = background; this.surface = surface;
        this.ink = ink; this.muted = muted; this.accent = accent;
        this.button = button; this.buttonText = buttonText;
    }
    static ThemePalette forUiMode(int uiMode) {
        // Configuration.UI_MODE_NIGHT_MASK = 0x30; UI_MODE_NIGHT_YES = 0x20.
        if ((uiMode & 0x30) == 0x20) {
            return new ThemePalette(true, 0xff101a1a, 0xff1b2a28, 0xffe4f1eb,
                    0xffb4c9c2, 0xff86d9bc, 0xff226c58, 0xffffffff);
        }
        return new ThemePalette(false, 0xfff1f6f3, 0xffffffff, 0xff162530,
                0xff4a5e68, 0xff18695a, 0xff18695a, 0xffffffff);
    }
}
