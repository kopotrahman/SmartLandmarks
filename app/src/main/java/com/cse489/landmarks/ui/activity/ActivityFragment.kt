package com.cse489.landmarks.ui.activity

import android.os.Bundle
import android.view.View
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.cse489.landmarks.R
import com.cse489.landmarks.ui.MainActivity
import com.cse489.landmarks.util.NetworkMonitor
import com.google.android.material.button.MaterialButton
import kotlinx.coroutines.launch

class ActivityFragment : Fragment(R.layout.fragment_activity) {

    private val vm: ActivityViewModel by viewModels()

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val recycler = view.findViewById<RecyclerView>(R.id.visitRecycler)
        val pending = view.findViewById<TextView>(R.id.pendingLabel)
        val syncNow = view.findViewById<MaterialButton>(R.id.syncNow)
        val empty = view.findViewById<TextView>(R.id.visitEmpty)

        val adapter = VisitAdapter(onRetry = { visit ->
            vm.retry(visit)
            (requireActivity() as MainActivity).snackbar("Retrying visit to \"${visit.landmarkTitle}\"…")
        })
        recycler.layoutManager = LinearLayoutManager(requireContext())
        recycler.adapter = adapter

        syncNow.setOnClickListener {
            vm.syncNow()
            val msg = if (NetworkMonitor.isOnline(requireContext())) "Syncing…" else "Offline — will sync when the internet is back."
            (requireActivity() as MainActivity).snackbar(msg)
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    vm.visits.collect { list ->
                        adapter.submitList(list)
                        empty.visibility = if (list.isEmpty()) View.VISIBLE else View.GONE
                    }
                }
                launch {
                    vm.outstanding.collect { count ->
                        pending.text = if (count == 0) "All visits synced" else "$count visit(s) waiting to sync / processing"
                    }
                }
            }
        }
    }
}
