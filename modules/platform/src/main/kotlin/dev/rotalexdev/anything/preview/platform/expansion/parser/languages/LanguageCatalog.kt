package dev.rotalexdev.anything.preview.platform.expansion.parser.languages

import dev.rotalexdev.anything.preview.platform.expansion.parser.core.LanguageRegistry
import dev.rotalexdev.anything.preview.platform.expansion.parser.core.LanguageSpec
import dev.rotalexdev.anything.preview.platform.expansion.parser.formats.cmakeGrammar
import dev.rotalexdev.anything.preview.platform.expansion.parser.formats.cmakeSpec
import dev.rotalexdev.anything.preview.platform.expansion.parser.formats.cssGrammar
import dev.rotalexdev.anything.preview.platform.expansion.parser.formats.cssSpec
import dev.rotalexdev.anything.preview.platform.expansion.parser.formats.csvGrammar
import dev.rotalexdev.anything.preview.platform.expansion.parser.formats.csvSpec
import dev.rotalexdev.anything.preview.platform.expansion.parser.formats.dockerfileGrammar
import dev.rotalexdev.anything.preview.platform.expansion.parser.formats.dockerfileSpec
import dev.rotalexdev.anything.preview.platform.expansion.parser.formats.envfileGrammar
import dev.rotalexdev.anything.preview.platform.expansion.parser.formats.envfileSpec
import dev.rotalexdev.anything.preview.platform.expansion.parser.formats.gitignoreGrammar
import dev.rotalexdev.anything.preview.platform.expansion.parser.formats.gitignoreSpec
import dev.rotalexdev.anything.preview.platform.expansion.parser.formats.gradleGrammar
import dev.rotalexdev.anything.preview.platform.expansion.parser.formats.gradleSpec
import dev.rotalexdev.anything.preview.platform.expansion.parser.formats.graphqlGrammar
import dev.rotalexdev.anything.preview.platform.expansion.parser.formats.graphqlSpec
import dev.rotalexdev.anything.preview.platform.expansion.parser.formats.htmlGrammar
import dev.rotalexdev.anything.preview.platform.expansion.parser.formats.htmlSpec
import dev.rotalexdev.anything.preview.platform.expansion.parser.formats.iniGrammar
import dev.rotalexdev.anything.preview.platform.expansion.parser.formats.iniSpec
import dev.rotalexdev.anything.preview.platform.expansion.parser.formats.jsonGrammar
import dev.rotalexdev.anything.preview.platform.expansion.parser.formats.jsonSpec
import dev.rotalexdev.anything.preview.platform.expansion.parser.formats.latexGrammar
import dev.rotalexdev.anything.preview.platform.expansion.parser.formats.latexSpec
import dev.rotalexdev.anything.preview.platform.expansion.parser.formats.makefileGrammar
import dev.rotalexdev.anything.preview.platform.expansion.parser.formats.makefileSpec
import dev.rotalexdev.anything.preview.platform.expansion.parser.formats.markdownGrammar
import dev.rotalexdev.anything.preview.platform.expansion.parser.formats.markdownSpec
import dev.rotalexdev.anything.preview.platform.expansion.parser.formats.nginxGrammar
import dev.rotalexdev.anything.preview.platform.expansion.parser.formats.nginxSpec
import dev.rotalexdev.anything.preview.platform.expansion.parser.formats.propertiesGrammar
import dev.rotalexdev.anything.preview.platform.expansion.parser.formats.propertiesSpec
import dev.rotalexdev.anything.preview.platform.expansion.parser.formats.protobufGrammar
import dev.rotalexdev.anything.preview.platform.expansion.parser.formats.protobufSpec
import dev.rotalexdev.anything.preview.platform.expansion.parser.formats.regexGrammar
import dev.rotalexdev.anything.preview.platform.expansion.parser.formats.regexSpec
import dev.rotalexdev.anything.preview.platform.expansion.parser.formats.scssGrammar
import dev.rotalexdev.anything.preview.platform.expansion.parser.formats.scssSpec
import dev.rotalexdev.anything.preview.platform.expansion.parser.formats.sqlGrammar
import dev.rotalexdev.anything.preview.platform.expansion.parser.formats.sqlSpec
import dev.rotalexdev.anything.preview.platform.expansion.parser.formats.systemdGrammar
import dev.rotalexdev.anything.preview.platform.expansion.parser.formats.systemdSpec
import dev.rotalexdev.anything.preview.platform.expansion.parser.formats.tomlGrammar
import dev.rotalexdev.anything.preview.platform.expansion.parser.formats.tomlSpec
import dev.rotalexdev.anything.preview.platform.expansion.parser.formats.xmlGrammar
import dev.rotalexdev.anything.preview.platform.expansion.parser.formats.xmlSpec
import dev.rotalexdev.anything.preview.platform.expansion.parser.formats.yamlGrammar
import dev.rotalexdev.anything.preview.platform.expansion.parser.formats.yamlSpec
import dev.rotalexdev.anything.preview.platform.expansion.parser.grammar.Grammar

/** Every catalog language and format, in declaration order. */
public val allLanguageSpecs: List<LanguageSpec> = listOf(
    kotlinSpec,
    javaSpec,
    scalaSpec,
    groovySpec,
    cSpec,
    cppSpec,
    csharpSpec,
    goSpec,
    rustSpec,
    swiftSpec,
    objectivecSpec,
    pythonSpec,
    rubySpec,
    phpSpec,
    javascriptSpec,
    typescriptSpec,
    dartSpec,
    luaSpec,
    perlSpec,
    rSpec,
    juliaSpec,
    haskellSpec,
    erlangSpec,
    elixirSpec,
    clojureSpec,
    fsharpSpec,
    visualbasicSpec,
    pascalSpec,
    fortranSpec,
    adaSpec,
    zigSpec,
    nimSpec,
    crystalSpec,
    bashSpec,
    powershellSpec,
    soliditySpec,
    assemblySpec,
    vimscriptSpec,
    lispSpec,
    schemeSpec,
    ocamlSpec,
    dlangSpec,
    gleamSpec,
    odinSpec,
    jsonSpec,
    yamlSpec,
    tomlSpec,
    xmlSpec,
    htmlSpec,
    cssSpec,
    scssSpec,
    markdownSpec,
    csvSpec,
    iniSpec,
    propertiesSpec,
    dockerfileSpec,
    makefileSpec,
    cmakeSpec,
    gradleSpec,
    sqlSpec,
    graphqlSpec,
    protobufSpec,
    latexSpec,
    regexSpec,
    gitignoreSpec,
    envfileSpec,
    nginxSpec,
    systemdSpec,
)

/** Grammar sketch per catalog language id. */
public fun allLanguageGrammars(): Map<String, Grammar> = mapOf(
    "kotlin" to kotlinGrammar(),
    "java" to javaGrammar(),
    "scala" to scalaGrammar(),
    "groovy" to groovyGrammar(),
    "c" to cGrammar(),
    "cpp" to cppGrammar(),
    "csharp" to csharpGrammar(),
    "go" to goGrammar(),
    "rust" to rustGrammar(),
    "swift" to swiftGrammar(),
    "objectivec" to objectivecGrammar(),
    "python" to pythonGrammar(),
    "ruby" to rubyGrammar(),
    "php" to phpGrammar(),
    "javascript" to javascriptGrammar(),
    "typescript" to typescriptGrammar(),
    "dart" to dartGrammar(),
    "lua" to luaGrammar(),
    "perl" to perlGrammar(),
    "r" to rGrammar(),
    "julia" to juliaGrammar(),
    "haskell" to haskellGrammar(),
    "erlang" to erlangGrammar(),
    "elixir" to elixirGrammar(),
    "clojure" to clojureGrammar(),
    "fsharp" to fsharpGrammar(),
    "visualbasic" to visualbasicGrammar(),
    "pascal" to pascalGrammar(),
    "fortran" to fortranGrammar(),
    "ada" to adaGrammar(),
    "zig" to zigGrammar(),
    "nim" to nimGrammar(),
    "crystal" to crystalGrammar(),
    "bash" to bashGrammar(),
    "powershell" to powershellGrammar(),
    "solidity" to solidityGrammar(),
    "assembly" to assemblyGrammar(),
    "vimscript" to vimscriptGrammar(),
    "lisp" to lispGrammar(),
    "scheme" to schemeGrammar(),
    "ocaml" to ocamlGrammar(),
    "dlang" to dlangGrammar(),
    "gleam" to gleamGrammar(),
    "odin" to odinGrammar(),
    "json" to jsonGrammar(),
    "yaml" to yamlGrammar(),
    "toml" to tomlGrammar(),
    "xml" to xmlGrammar(),
    "html" to htmlGrammar(),
    "css" to cssGrammar(),
    "scss" to scssGrammar(),
    "markdown" to markdownGrammar(),
    "csv" to csvGrammar(),
    "ini" to iniGrammar(),
    "properties" to propertiesGrammar(),
    "dockerfile" to dockerfileGrammar(),
    "makefile" to makefileGrammar(),
    "cmake" to cmakeGrammar(),
    "gradle" to gradleGrammar(),
    "sql" to sqlGrammar(),
    "graphql" to graphqlGrammar(),
    "protobuf" to protobufGrammar(),
    "latex" to latexGrammar(),
    "regex" to regexGrammar(),
    "gitignore" to gitignoreGrammar(),
    "envfile" to envfileGrammar(),
    "nginx" to nginxGrammar(),
    "systemd" to systemdGrammar(),
)

/** Shared registry over the whole catalog. */
public val languageRegistry: LanguageRegistry = LanguageRegistry(allLanguageSpecs)
