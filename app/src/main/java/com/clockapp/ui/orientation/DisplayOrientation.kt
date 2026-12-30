package com.clockapp.ui.orientation

import com.clockapp.domain.model.DisplayOrientation as DomainDisplayOrientation
import com.clockapp.domain.model.ResolvedOrientation as DomainResolvedOrientation
import com.clockapp.domain.model.resolveOrientation as domainResolveOrientation

typealias DisplayOrientation = DomainDisplayOrientation
typealias ResolvedOrientation = DomainResolvedOrientation

fun resolveOrientation(
    selected: DisplayOrientation,
    viewportWidthPx: Int,
    viewportHeightPx: Int
): ResolvedOrientation = domainResolveOrientation(selected, viewportWidthPx, viewportHeightPx)
