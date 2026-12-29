package com.lagradost.quicknovel

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment

/**
 * Lightweight hidden start destination for `nav_host_fragment`.
 *
 * Root tabs and Browse (`MainPageScreen`) live persistently inside `compose_root` so switching
 * tabs never destroys/recreates fragments or flashes black. `nav_host_fragment` stays hidden on
 * this empty root until a fragment destination such as `ResultFragment2` is pushed.
 */
class EmptyNavRootFragment : Fragment() {
    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View = View(inflater.context).apply {
        visibility = View.GONE
    }
}
