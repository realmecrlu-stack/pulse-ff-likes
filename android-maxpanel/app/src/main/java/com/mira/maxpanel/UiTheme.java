package com.mira.maxpanel;

/**
 * APPLE-LIKE DARK THEME
 *
 * EDITE ESTE ARQUIVO para alterar TODAS as cores e os tamanhos.
 * RGB Android: 0xAARRGGBB. Ex.: 0xff0a84ff é azul iOS.
 *
 * Não há gráficos ESP nesta edição.
 */
public final class UiTheme {
    private UiTheme(){}

    // 1. Nomes e rótulos
    public static final String APP_TITLE="AIM · DARK";
    public static final String PANEL_TITLE="Aim Control";
    public static final String BUBBLE_TEXT="AIM";

    // 2. Paleta dark inspirada no iOS
    public static final int BACKGROUND=0xff08080a;    // fundo preto
    public static final int CARD=0xff1c1c1e;          // cartão escuro
    public static final int CARD_ALT=0xff2c2c2e;      // campo/slider
    public static final int BLUE=0xff0a84ff;          // destaque azul
    public static final int BLUE_DIM=0xff134a80;      // bolha fechada
    public static final int GREEN=0xff30d158;         // estado ativo
    public static final int WHITE=0xfff5f5f7;         // texto primário
    public static final int SECONDARY=0xff98989f;     // texto secundário
    public static final int DIVIDER=0xff38383a;       // divisores
    public static final int WARNING=0xffffd60a;       // aviso

    // 3. Proporções
    public static final int BUBBLE_DP=58;
    public static final int PANEL_DP=306;
    public static final int RADIUS_DP=21;
}