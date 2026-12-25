allprojects { tasks.withType<Test>().configureEach { maxHeapSize = "3g"; outputs.upToDateWhen { false } } }
