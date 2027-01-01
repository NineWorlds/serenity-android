/*
 * The MIT License (MIT) Copyright (c) 2012 David Carver Permission is hereby granted, free of
 * charge, to any person obtaining a copy of this software and associated documentation files (the
 * "Software"), to deal in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell copies of the Software,
 * and to permit persons to whom the Software is furnished to do so, subject to the following
 * conditions:
 *
 * <p>The above copyright notice and this permission notice shall be included in all copies or
 * substantial portions of the Software.
 *
 * <p>THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR IMPLIED, INCLUDING
 * BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND
 * NONINFRINGEMENT. IN NO EVENT SHALL THE AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM,
 * DAMAGES OR OTHER LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE SOFTWARE.
 */
package us.nineworlds.serenity.injection.modules

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import org.assertj.core.api.Assertions.assertThat
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import toothpick.Toothpick
import us.nineworlds.serenity.common.domain.repository.PreferencesRepository
import us.nineworlds.serenity.data.DataStorePreferencesRepository
import us.nineworlds.serenity.di.DataStoreModule

/**
 * Module smoke test for the SPEC-002 tracer bullet: the production
 * [SerenityModule] binding for [PreferencesRepository] must resolve to the
 * DataStore-backed implementation (wired through [DataStoreModule]), proving
 * the end-to-end binding swap in real Toothpick wiring.
 */
@RunWith(RobolectricTestRunner::class)
class SerenityModuleBindingTest {

    @After
    fun tearDown() {
        Toothpick.reset()
    }

    @Test
    fun `PreferencesRepository binding resolves to DataStore implementation`() {
        val scope = Toothpick.openScope("SerenityModuleBindingTest")
        scope.installModules(
            AndroidModule(ApplicationProvider.getApplicationContext<Application>()),
            SerenityModule(),
            DataStoreModule(ApplicationProvider.getApplicationContext())
        )

        val repository = scope.getInstance(PreferencesRepository::class.java)

        assertThat(repository).isInstanceOf(DataStorePreferencesRepository::class.java)
    }
}
