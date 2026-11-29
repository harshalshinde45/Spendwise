package com.spendwise.companion.ui.adapter

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.spendwise.companion.data.model.ParsedTransaction
import com.spendwise.companion.databinding.ItemTransactionBinding
import java.util.Locale

class TransactionAdapter(
    private var transactions: List<ParsedTransaction> = emptyList()
) : RecyclerView.Adapter<TransactionAdapter.TransactionViewHolder>() {

    class TransactionViewHolder(val binding: ItemTransactionBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): TransactionViewHolder {
        val binding = ItemTransactionBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return TransactionViewHolder(binding)
    }

    override fun onBindViewHolder(holder: TransactionViewHolder, position: Int) {
        val txn = transactions[position]
        holder.binding.tvItemMerchant.text = txn.merchant.ifBlank { txn.category }
        val rupees = txn.amountPaise / 100.0
        val prefix = if (txn.type == "refund" || txn.type == "income") "+" else ""
        holder.binding.tvItemAmount.text = String.format(Locale.getDefault(), "%s₹%.2f", prefix, rupees)

        val refPart = if (!txn.transactionReference.isNullOrBlank()) " • Ref: ${txn.transactionReference}" else ""
        holder.binding.tvItemMeta.text = "${txn.paymentMethod} • ${txn.rawSender}$refPart • ${txn.date}"
    }

    override fun getItemCount(): Int = transactions.size

    fun updateData(newItems: List<ParsedTransaction>) {
        transactions = newItems
        notifyDataSetChanged()
    }
}
