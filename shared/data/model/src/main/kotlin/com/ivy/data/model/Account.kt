package com.ivy.data.model

import com.ivy.data.model.primitive.AssetCode
import com.ivy.data.model.primitive.ColorInt
import com.ivy.data.model.primitive.IconAsset
import com.ivy.data.model.primitive.NotBlankTrimmedString
import com.ivy.data.model.sync.Identifiable
import com.ivy.data.model.sync.UniqueId
import java.util.UUID

@JvmInline
value class AccountId(override val value: UUID) : UniqueId

data class Account(
    override val id: AccountId,
    val name: NotBlankTrimmedString,
    val asset: AssetCode,
    val color: ColorInt,
    val icon: IconAsset?,
    val includeInBalance: Boolean,
    override val orderNum: Double,
    // A default keeps the many existing call sites creating regular accounts
    @Suppress("DataClassDefaultValues")
    val type: AccountType = AccountType.Regular,
) : Identifiable<AccountId>, Reorderable

enum class AccountType {
    Regular,

    /**
     * Tracks physical gold. The balance (from transactions) is the amount invested,
     * while the market value comes from the gold purchases and the current gold price.
     */
    Gold,
}
