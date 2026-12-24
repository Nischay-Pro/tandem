package app.tandemforactual.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import app.tandemforactual.data.planning.ShareState
import app.tandemforactual.ui.core.TANDEM_STATUS_CHIP_TINT_ALPHA
import app.tandemforactual.ui.design.feedback.badgeTint
import app.tandemforactual.ui.design.templates.appBackgroundBrush
import app.tandemforactual.ui.design.templates.tandemSwitchThumbColor
import app.tandemforactual.ui.design.templates.typeChipFill
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.ColorVisionMode
import app.tandemforactual.ui.design.theme.TandemPalette
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.design.theme.tandemPaletteFor
import app.tandemforactual.ui.design.theme.wcagContrastRatio
import app.tandemforactual.ui.feature.sharedbills.shareStateColor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class TandemThemeContrastTest {
    private val everyPalette =
        ThemeMode.entries
            .flatMap { mode ->
                listOf(false, true).map { systemIsDark -> mode to systemIsDark }
            }.flatMap { (mode, systemIsDark) ->
                AccentChoice.entries.map { accent ->
                    "$mode/${if (systemIsDark) "dark" else "light"} system/$accent" to
                        tandemPaletteFor(mode, systemIsDark, accent)
                }
            }
    private val everyVariant =
        ThemeMode.entries.flatMap { mode ->
            listOf(false, true).flatMap { systemIsDark ->
                AccentChoice.entries.flatMap { accent ->
                    ColorVisionMode.entries.flatMap { vision ->
                        listOf(false, true).map { highContrast ->
                            val label = "$mode/${if (systemIsDark) "dark" else "light"} system/$accent/$vision/contrast $highContrast"
                            label to tandemPaletteFor(mode, systemIsDark, accent, vision, highContrast)
                        }
                    }
                }
            }
        }
    private val colourBlindVision = listOf(ColourVision.DEUTERANOPIA, ColourVision.PROTANOPIA)

    @Test
    fun designPresetsHaveDistinctLightAndDarkSurfacePalettes() {
        val modernLight = tandemPaletteFor(ThemeMode.LIGHT, systemIsDark = false, accent = AccentChoice.ACTUAL_PURPLE)
        val clarityLight = tandemPaletteFor(ThemeMode.LIGHT, systemIsDark = false, accent = AccentChoice.CLARITY)
        val warmLight = tandemPaletteFor(ThemeMode.LIGHT, systemIsDark = false, accent = AccentChoice.WARM)
        val modernDark = tandemPaletteFor(ThemeMode.DARK, systemIsDark = true, accent = AccentChoice.ACTUAL_PURPLE)
        val clarityDark = tandemPaletteFor(ThemeMode.DARK, systemIsDark = true, accent = AccentChoice.CLARITY)
        val warmDark = tandemPaletteFor(ThemeMode.DARK, systemIsDark = true, accent = AccentChoice.WARM)

        assertNotEquals(modernLight.background, clarityLight.background)
        assertNotEquals(modernLight.background, warmLight.background)
        assertNotEquals(clarityLight.background, warmLight.background)
        assertNotEquals(modernDark.background, clarityDark.background)
        assertNotEquals(modernDark.background, warmDark.background)
        assertNotEquals(clarityDark.background, warmDark.background)
    }

    @Test
    fun textAccentsAndStatusColorsMeetWcagContrastInEveryThemeAndAccent() {
        val themes = ThemeMode.entries.flatMap { mode -> listOf(mode to false, mode to true) }
        themes.forEach { (mode, systemIsDark) ->
            AccentChoice.entries.forEach { accent ->
                val palette = tandemPaletteFor(mode, systemIsDark, accent)
                val textSurfaces = listOf(palette.background, palette.surface, palette.raised, palette.accentSurface)
                val checks =
                    listOf(
                        "primary text" to (palette.text to textSurfaces),
                        "muted text" to (palette.muted to textSurfaces),
                        "accent" to (palette.accent to textSurfaces),
                        "positive status" to (palette.positive to listOf(palette.background, palette.surface, palette.raised)),
                        "syncing status" to (palette.syncing to listOf(palette.background, palette.surface, palette.raised)),
                        "warning status" to (palette.warning to listOf(palette.background, palette.surface, palette.raised)),
                        "negative status" to (palette.negative to listOf(palette.background, palette.surface, palette.raised)),
                        "approve" to (palette.approve to listOf(palette.background, palette.surface, palette.raised)),
                        "decline" to (palette.decline to listOf(palette.background, palette.surface, palette.raised)),
                    )

                checks.forEach { (label, pair) ->
                    val (foreground, backgrounds) = pair
                    backgrounds.forEach { background ->
                        assertTrue(
                            wcagContrastRatio(foreground, background) >= 4.5f,
                            "$label contrast is below 4.5:1 in $mode with $accent on $background",
                        )
                    }
                }
                assertTrue(
                    wcagContrastRatio(palette.accentContent, palette.accent) >= 4.5f,
                    "Accent button text contrast is below 4.5:1 in $mode with $accent",
                )
                assertTrue(
                    wcagContrastRatio(palette.negativeContent, palette.negative) >= 4.5f,
                    "Text on the negative color is below 4.5:1 in $mode with $accent",
                )
                listOf(
                    "approve" to (palette.approveContent to palette.approve),
                    "decline" to (palette.declineContent to palette.decline),
                ).forEach { (label, colors) ->
                    assertTrue(
                        wcagContrastRatio(colors.first, colors.second) >= 3f,
                        "$label mark contrast is below 3:1 in $mode with $accent",
                    )
                    listOf(palette.background, palette.surface, palette.raised).forEach { background ->
                        assertTrue(
                            wcagContrastRatio(colors.second, background) >= 3f,
                            "$label action contrast is below 3:1 in $mode with $accent on $background",
                        )
                    }
                }
            }
        }
    }

    @Test
    fun theDotForSomethingWaitingStandsOutInEveryThemeAndColorVisionMode() {
        val palettes =
            ThemeMode.entries.flatMap { mode ->
                ColorVisionMode.entries.flatMap { vision ->
                    AccentChoice.entries.flatMap { accent ->
                        listOf(false, true).map { highContrast ->
                            "$mode/$vision/$accent/high contrast $highContrast" to
                                tandemPaletteFor(mode, systemIsDark = false, accent, vision, highContrast)
                        }
                    }
                }
            }
        palettes.forEach { (name, palette) ->
            listOf(palette.background, palette.surface, palette.raised).forEach { behind ->
                assertTrue(wcagContrastRatio(palette.attention, behind) >= 3f, "the dot is below 3:1 in $name on $behind")
            }
        }
    }

    @Test
    fun statusChipLabelsMeetTextContrastOnTintedSurfaces() {
        everyPalette.forEach { (name, palette) ->
            val statusTones =
                listOf(
                    "accent" to palette.accent,
                    "syncing" to palette.syncing,
                    "positive" to palette.positive,
                    "warning" to palette.warning,
                    "negative" to palette.negative,
                )
            statusTones.forEach { (label, tone) ->
                listOf(palette.background, palette.surface, palette.raised).forEach { surface ->
                    val tintedSurface = tone.copy(alpha = TANDEM_STATUS_CHIP_TINT_ALPHA).compositeOver(surface)
                    assertTrue(
                        wcagContrastRatio(tone, tintedSurface) >= 4.5f,
                        "$label chip text is below 4.5:1 in $name on $surface",
                    )
                }
            }
        }
    }

    @Test
    fun typeChipLabelsStayReadableOnTheirTintInEveryVariant() {
        everyVariant.forEach { (name, palette) ->
            listOf("income" to palette.positive, "transfer" to palette.accent, "spending" to palette.negative).forEach { (type, tone) ->
                val surfaces = if (palette.highContrast) listOf(palette.surface) else listOf(palette.background, palette.surface)
                surfaces.forEach { surface ->
                    val ratio = wcagContrastRatio(tone, typeChipFill(tone, palette.highContrast).compositeOver(surface))
                    assertTrue(ratio >= 4.5f, "$type chip text is $ratio:1 in $name on $surface")
                }
            }
        }
    }

    @Test
    fun textAndSelectionMarksMeetContrastInEveryVariant() {
        everyVariant.forEach { (name, palette) ->
            val surfaces = listOf(palette.background, palette.surface, palette.raised)
            surfaces.forEach { surface ->
                listOf("text" to palette.text, "muted" to palette.muted, "accent" to palette.accent).forEach { (what, color) ->
                    assertTrue(wcagContrastRatio(color, surface) >= 4.5f, "$what text is below 4.5:1 in $name on $surface")
                }
                assertTrue(wcagContrastRatio(palette.outline, surface) >= 3f, "outline is below 3:1 in $name on $surface")
                assertTrue(wcagContrastRatio(palette.accent, surface) >= 3f, "selection mark is below 3:1 in $name on $surface")
            }
            assertTrue(wcagContrastRatio(palette.accent, palette.accentSurface) >= 4.5f, "selected text is below 4.5:1 in $name")
        }
    }

    @Test
    fun moneyAndStatusColoursStayApartWithColourBlindness() {
        everyPalette.forEach { (name, palette) ->
            val pairs =
                listOf(
                    Triple("positive", "negative", 30.0) to (palette.positive to palette.negative),
                    Triple("positive", "warning", 30.0) to (palette.positive to palette.warning),
                    Triple("positive", "syncing", 25.0) to (palette.positive to palette.syncing),
                    Triple("syncing", "negative", 30.0) to (palette.syncing to palette.negative),
                    Triple("syncing", "warning", 30.0) to (palette.syncing to palette.warning),
                )
            pairs.forEach { (rule, colors) ->
                val (first, second, minimum) = rule
                (colourBlindVision + ColourVision.TYPICAL).forEach { vision ->
                    val difference = deltaE(colors.first, colors.second, vision)
                    assertTrue(difference >= minimum, "$first and $second are only ΔE $difference apart with $vision in $name")
                }
            }
            assertTrue(deltaE(palette.warning, palette.negative) >= 30.0, "warning and negative are too close in $name")
        }
    }

    @Test
    fun categoryColoursAreVisibleDistinctAndApartFromStatusColours() {
        everyPalette.forEach { (name, palette) ->
            val categories = palette.categories
            val reserved = listOf(palette.positive, palette.syncing, palette.warning, palette.negative, palette.muted)
            assertEquals(8, categories.size)
            categories.forEachIndexed { index, color ->
                listOf(palette.background, palette.surface, palette.raised).forEach { background ->
                    assertTrue(wcagContrastRatio(color, background) >= 3f, "category $index is below 3:1 in $name")
                }
                reserved.forEach { status ->
                    assertTrue(deltaE(color, status) >= 15.0, "category $index looks like a status colour in $name")
                }
                val next = categories[(index + 1) % categories.size]
                assertTrue(deltaE(color, next) >= 18.0, "categories $index and next are too close in $name")
                colourBlindVision.forEach { vision ->
                    assertTrue(deltaE(color, next, vision) >= 25.0, "categories $index and next merge with $vision in $name")
                }
            }
            categories.indices.forEach { first ->
                (first + 1 until categories.size).forEach { second ->
                    assertTrue(
                        deltaE(categories[first], categories[second]) >= 18.0,
                        "categories $first and $second are too close in $name",
                    )
                }
            }
        }
    }

    @Test
    fun outlinesMeetNonTextContrastOnEverySurface() {
        everyPalette.forEach { (name, palette) ->
            listOf(palette.background, palette.surface, palette.raised).forEach { background ->
                assertTrue(wcagContrastRatio(palette.outline, background) >= 3f, "outline is below 3:1 in $name")
            }
        }
    }

    @Test
    fun switchThumbsMeetNonTextContrastInEveryTheme() {
        everyPalette.forEach { (name, palette) ->
            val uncheckedThumb = tandemSwitchThumbColor(checked = false, enabled = true, palette = palette)
            assertEquals(palette.surface, uncheckedThumb, "Unchecked switch thumb should use the surface color in $name")
            assertTrue(
                wcagContrastRatio(uncheckedThumb, palette.outline) >= 3f,
                "Unchecked switch thumb is below 3:1 on its track in $name",
            )

            val checkedThumb = tandemSwitchThumbColor(checked = true, enabled = true, palette = palette)
            assertEquals(palette.accentContent, checkedThumb, "Checked switch thumb should use accent content in $name")
            assertTrue(
                wcagContrastRatio(checkedThumb, palette.accent) >= 3f,
                "Checked switch thumb is below 3:1 on its track in $name",
            )
            assertEquals(palette.muted, tandemSwitchThumbColor(checked = false, enabled = false, palette = palette))
            assertEquals(palette.muted, tandemSwitchThumbColor(checked = true, enabled = false, palette = palette))
        }
    }

    @Test
    fun feedbackActionTextMeetsContrastOnTintedSurfaces() {
        everyPalette.forEach { (name, palette) ->
            val feedbackTones =
                listOf(
                    "info" to palette.accent,
                    "success" to palette.positive,
                    "warning" to palette.warning,
                    "error" to palette.negative,
                )
            feedbackTones.forEach { (kind, tone) ->
                listOf(palette.background, palette.surface, palette.raised).forEach { surface ->
                    val bannerSurface = tone.copy(alpha = 0.08f).compositeOver(surface)
                    val actionSurface = tone.copy(alpha = 0.16f).compositeOver(bannerSurface)
                    assertTrue(
                        wcagContrastRatio(palette.text, actionSurface) >= 4.5f,
                        "$kind feedback action text is below 4.5:1 in $name on $surface",
                    )
                }
            }
        }
    }

    @Test
    fun notTrackedShareBadgeTextMeetsContrastOnTintedSurfaces() {
        everyPalette.forEach { (name, palette) ->
            val color = shareStateColor(ShareState.NOT_TRACKED, palette)
            assertEquals(palette.muted, color, "Not tracked should use readable neutral text in $name")
            listOf(palette.background, palette.surface, palette.raised).forEach { surface ->
                val badgeSurface = color.copy(alpha = 0.13f).compositeOver(surface)
                assertTrue(
                    wcagContrastRatio(color, badgeSurface) >= 4.5f,
                    "Not tracked badge text is below 4.5:1 in $name on $surface",
                )
            }
        }
    }

    @Test
    fun paidIsGreenAndNotPaidIsRedAndBothStayReadableOnCards() {
        everyPalette.forEach { (name, palette) ->
            assertEquals(palette.approve, shareStateColor(ShareState.PAID, palette), "Paid should be green in $name")
            assertEquals(palette.decline, shareStateColor(ShareState.MISSING, palette), "Not paid should be red in $name")
            listOf(ShareState.PAID, ShareState.MISSING).forEach { state ->
                val color = shareStateColor(state, palette)
                listOf(palette.surface, palette.raised).forEach { surface ->
                    assertTrue(
                        wcagContrastRatio(color, badgeTint(color).compositeOver(surface)) >= 4.5f,
                        "$state badge text is below 4.5:1 in $name on $surface",
                    )
                }
            }
        }
    }

    @Test
    fun colorVisionModesMeetContrastAndTargetSeparation() {
        val themes = ThemeMode.entries.flatMap { mode -> listOf(mode to false, mode to true) }
        val targetChecks =
            mapOf(
                ColorVisionMode.RED_GREEN to (listOf(ColourVision.DEUTERANOPIA, ColourVision.PROTANOPIA) to 30.0),
                ColorVisionMode.BLUE_YELLOW to (listOf(ColourVision.TRITANOPIA) to 30.0),
                ColorVisionMode.COMPLETE to (listOf(ColourVision.ACHROMATOPSIA) to 20.0),
            )
        targetChecks.forEach { (colorVision, rule) ->
            val (visions, minDelta) = rule
            themes.forEach { (mode, systemIsDark) ->
                AccentChoice.entries.forEach { accent ->
                    val palette = tandemPaletteFor(mode, systemIsDark, accent, colorVision)
                    val label = "$mode/${if (systemIsDark) "dark" else "light"}/$accent/$colorVision"
                    assertColorVisionPalette(palette, label, visions, minDelta)
                }
            }
        }
    }

    private fun assertColorVisionPalette(
        palette: app.tandemforactual.ui.design.theme.TandemPalette,
        label: String,
        visions: List<ColourVision>,
        minDelta: Double,
    ) {
        val surfaces = listOf(palette.background, palette.surface, palette.raised)
        val statuses =
            listOf(
                "positive" to palette.positive,
                "syncing" to palette.syncing,
                "warning" to palette.warning,
                "negative" to palette.negative,
                "approve" to palette.approve,
                "decline" to palette.decline,
            )
        statuses.forEach { (name, tone) ->
            surfaces.forEach { surface ->
                assertTrue(wcagContrastRatio(tone, surface) >= 4.5f, "$name contrast below 4.5:1 in $label on $surface")
                val chip = tone.copy(alpha = TANDEM_STATUS_CHIP_TINT_ALPHA).compositeOver(surface)
                assertTrue(wcagContrastRatio(tone, chip) >= 4.5f, "$name chip contrast below 4.5:1 in $label on $surface")
            }
        }
        assertTrue(wcagContrastRatio(palette.negativeContent, palette.negative) >= 4.5f, "negative content below 4.5:1 in $label")
        listOf(palette.approve, palette.decline).forEach { badge ->
            surfaces.forEach { surface ->
                assertTrue(wcagContrastRatio(badge, badgeTint(badge).compositeOver(surface)) >= 4.5f, "badge below 4.5:1 in $label")
            }
        }
        visions.forEach { vision ->
            assertTrue(deltaE(palette.positive, palette.negative, vision) >= minDelta, "positive/negative too close with $vision in $label")
            assertTrue(deltaE(palette.approve, palette.decline, vision) >= minDelta, "approve/decline too close with $vision in $label")
        }
        assertEquals(8, palette.categories.size)
        palette.categories.forEachIndexed { index, color ->
            surfaces.forEach { surface ->
                assertTrue(wcagContrastRatio(color, surface) >= 3f, "category $index contrast below 3:1 in $label")
            }
        }
    }

    @Test
    fun highContrastStrengthensTextAndBoundariesInEveryAppearanceCombination() {
        val themes = ThemeMode.entries.flatMap { mode -> listOf(mode to false, mode to true) }
        themes.forEach { (mode, systemIsDark) ->
            AccentChoice.entries.forEach { accent ->
                ColorVisionMode.entries.forEach { vision ->
                    val standard = tandemPaletteFor(mode, systemIsDark, accent, vision)
                    assertEquals(standard, tandemPaletteFor(mode, systemIsDark, accent, vision, highContrast = false))
                    val high = tandemPaletteFor(mode, systemIsDark, accent, vision, highContrast = true)
                    val label = "$mode/$systemIsDark/$accent/$vision"
                    assertHighContrastPalette(standard, high, label)
                    if (mode == ThemeMode.PURE_BLACK) assertEquals(Color.Black, high.background)
                }
            }
        }
    }

    private fun assertHighContrastPalette(
        standard: TandemPalette,
        high: TandemPalette,
        label: String,
    ) {
        val surfaces = listOf(high.background, high.surface, high.raised, high.accentSurface)
        surfaces.forEach { surface ->
            listOf(high.text, high.muted, high.accent).forEach { text ->
                assertTrue(wcagContrastRatio(text, surface) >= 7f, "$label: $text on $surface below 7:1")
            }
            listOf(high.border, high.outline).forEach { boundary ->
                assertTrue(wcagContrastRatio(boundary, surface) >= 3f, "$label: boundary on $surface below 3:1")
            }
            assertTrue(wcagContrastRatio(high.outline, surface) >= wcagContrastRatio(standard.outline, surface))
        }
        assertTrue(wcagContrastRatio(high.accentContent, high.accent) >= 7f, "$label: accent button below 7:1")
        // Keep the chosen color-vision palette.
        assertEquals(standard.categories, high.categories)
        assertEquals(standard.positive, high.positive)
        assertEquals(standard.negative, high.negative)
        assertEquals(standard.warning, high.warning)
        assertEquals(standard.syncing, high.syncing)
        assertTrue(wcagContrastRatio(high.surface, high.background) >= 1.2f, "$label: page and card blend together")
        assertTrue(wcagContrastRatio(high.surface, high.raised) >= 1.35f, "$label: icon tile blends into card")
    }

    @Test
    fun pureBlackStaysBlack() {
        AccentChoice.entries.forEach { accent ->
            val palette = tandemPaletteFor(ThemeMode.PURE_BLACK, systemIsDark = false, accent = accent)
            assertEquals(Color.Black, palette.background)
            assertEquals(
                appBackgroundBrush("Low-motion glow", palette, pureBlack = true),
                appBackgroundBrush("Solid surface", palette, pureBlack = true),
            )
        }
    }
}
