package com.localify.app

import com.localify.app.widget.WidgetSize
import com.localify.app.widget.widgetSizeFor
import org.junit.Assert.assertEquals
import org.junit.Test

class WidgetSizeTest {
    @Test fun unknownSize_isStandard() = assertEquals(WidgetSize.Standard, widgetSizeFor(0, 0))
    @Test fun narrow_isCompact() = assertEquals(WidgetSize.Compact, widgetSizeFor(110, 70))
    @Test fun narrowAndTall_stillCompact() = assertEquals(WidgetSize.Compact, widgetSizeFor(150, 200))
    @Test fun wideAndShort_isStandard() = assertEquals(WidgetSize.Standard, widgetSizeFor(250, 70))
    @Test fun wideAndTall_isLarge() = assertEquals(WidgetSize.Large, widgetSizeFor(250, 110))
    @Test fun boundaryWidth180_isNotCompact() = assertEquals(WidgetSize.Standard, widgetSizeFor(180, 70))
}
