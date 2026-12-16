package com.mudahdeal.adblock.ui

import com.mudahdeal.adblock.R
import com.mudahdeal.adblock.filter.BlockCategory

/** Nama pendek kategori untuk laporan. */
val BlockCategory.label: Int
    get() = when (this) {
        BlockCategory.ADS -> R.string.label_ads
        BlockCategory.MALWARE -> R.string.label_malware
        BlockCategory.GAMBLING -> R.string.label_gambling
        BlockCategory.ADULT -> R.string.label_adult
        BlockCategory.SOCIAL -> R.string.label_social
    }
