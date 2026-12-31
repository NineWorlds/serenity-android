package us.nineworlds.serenity.di

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isInstanceOf
import assertk.assertions.isSameInstanceAs
import javax.inject.Inject
import org.junit.After
import org.junit.Before
import org.junit.Test
import toothpick.Scope
import toothpick.Toothpick
import toothpick.config.Module
import us.nineworlds.serenity.common.annotations.InjectionConstants

class ToothpickViewModelFactoryTest {

    internal interface FakeDependency {
        val label: String
    }

    internal class FakeDependencyImpl(override val label: String) : FakeDependency

    internal class SampleViewModel @Inject constructor(
        val dependency: FakeDependency
    ) : ViewModel()

    internal class SampleHost {
        @Inject
        lateinit var viewModelFactory: ViewModelProvider.Factory
    }

    private lateinit var scope: Scope

    @Before
    fun setUp() {
        Toothpick.reset()
        scope = Toothpick.openScope(InjectionConstants.APPLICATION_SCOPE)
    }

    @After
    fun tearDown() {
        Toothpick.reset()
    }

    @Test
    fun `ToothpickViewModelFactory instantiates ViewModel with Toothpick-injected dependencies`() {
        val dep = FakeDependencyImpl("injected-repo")
        scope.installTestModules(
            Module().apply {
                bind(FakeDependency::class.java).toInstance(dep)
            }
        )

        val factory = ToothpickViewModelFactory { scope }
        val viewModel = factory.create(SampleViewModel::class.java)

        assertThat(viewModel.dependency).isSameInstanceAs(dep)
        assertThat(viewModel.dependency.label).isEqualTo("injected-repo")
    }

    @Test
    fun `ViewModelModule binds ViewModelProvider Factory for @Inject into UI hosts`() {
        val dep = FakeDependencyImpl("from-module")
        scope.installTestModules(
            ViewModelModule(),
            Module().apply {
                bind(FakeDependency::class.java).toInstance(dep)
            }
        )

        val host = SampleHost()
        Toothpick.inject(host, scope)

        assertThat(host.viewModelFactory).isInstanceOf(ToothpickViewModelFactory::class)
        val viewModel = host.viewModelFactory.create(SampleViewModel::class.java)
        assertThat(viewModel.dependency).isSameInstanceAs(dep)
    }
}
