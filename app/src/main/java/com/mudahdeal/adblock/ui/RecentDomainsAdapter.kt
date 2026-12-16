package com.mudahdeal.adblock.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.TextView
import com.mudahdeal.adblock.R
import com.mudahdeal.adblock.data.BlockStats.RecentDomain
import com.mudahdeal.adblock.filter.BlockCategory

class RecentDomainsAdapter(private val inflater: LayoutInflater) : BaseAdapter() {
    private var domains: List<RecentDomain> = emptyList()

    fun submit(newDomains: List<RecentDomain>) {
        if (newDomains == domains) return
        domains = newDomains
        notifyDataSetChanged()
    }

    override fun getCount() = domains.size
    override fun getItem(position: Int) = domains[position]
    override fun getItemId(position: Int) = position.toLong()

    override fun getView(position: Int, recycled: View?, parent: ViewGroup): View {
        val view = recycled ?: inflater.inflate(R.layout.item_domain, parent, false)
        val domain = domains[position]
        view.findViewById<TextView>(R.id.domain).text = domain.name
        view.findViewById<TextView>(R.id.count).text = view.context.getString(R.string.times, domain.count)
        val label = when (domain.category) {
            BlockCategory.GAMBLING -> R.string.label_gambling
            BlockCategory.MALWARE -> R.string.label_malware
            BlockCategory.ADS -> null
        }
        view.findViewById<TextView>(R.id.category).apply {
            visibility = if (label == null) View.GONE else View.VISIBLE
            if (label != null) setText(label)
        }
        return view
    }
}
