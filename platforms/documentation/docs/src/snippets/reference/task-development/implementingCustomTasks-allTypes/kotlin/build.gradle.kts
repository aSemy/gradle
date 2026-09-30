// tag::all-types[]
abstract class AllTypes : DefaultTask() {

    //inputs
    @Input
    abstract val inputString: Property<String>
    @InputFile
    abstract val inputFile: RegularFileProperty
    @InputDirectory
    abstract val inputDirectory: DirectoryProperty
    @InputFiles
    abstract val inputFileCollection: ConfigurableFileCollection
    @Classpath
    abstract val inputClasspath: ConfigurableFileCollection

    // outputs
    @OutputFile
    abstract val outputFile: RegularFileProperty
    @OutputDirectory
    abstract val outputDirectory: DirectoryProperty
    @OutputFiles
    abstract val outputFiles: ConfigurableFileCollection
    @OutputDirectories
    abstract val outputDirectories: ConfigurableFileCollection
}
// end::all-types[]
