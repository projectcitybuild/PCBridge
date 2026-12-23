package com.projectcitybuild.pcbridge.core.l10n

import net.kyori.adventure.text.Component

class PaginationStrings internal constructor() {
    val pagePrevButton = mm("<${Hex.LINK}>[← Prev]</${Hex.LINK}>")

    val pageNextButton = mm("<${Hex.LINK}>[Next →]</${Hex.LINK}>")

    val pagePrevButtonHover = Component.text("Click for previous page")

    val pageNextButtonHover = Component.text("Click for next page")

    val pageLabel = "Page"

    val errorPageNotFound = mm("<${Hex.ERROR}>Page not found</${Hex.ERROR}>")
}
