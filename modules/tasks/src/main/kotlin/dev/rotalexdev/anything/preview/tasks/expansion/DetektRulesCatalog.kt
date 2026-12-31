package dev.rotalexdev.anything.preview.tasks.expansion

/*
 * detekt rule catalog by rule set.
 */
/** detekt rules by rule set (chunk A, 56 entries). */
public object DetektRuleChunkA {
    /** Entries in chunk A. */
    public val entries: List<DetektRuleDescriptor> = listOf(
        DetektRuleDescriptor(
            id = "CyclomaticComplexMethod",
            ruleSet = "complexity",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "CognitiveComplexMethod",
            ruleSet = "complexity",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "ComplexCondition",
            ruleSet = "complexity",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "ComplexInterface",
            ruleSet = "complexity",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "LargeClass",
            ruleSet = "complexity",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "LongMethod",
            ruleSet = "complexity",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "LongParameterList",
            ruleSet = "complexity",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "NestedBlockDepth",
            ruleSet = "complexity",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "TooManyFunctions",
            ruleSet = "complexity",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "NamedArguments",
            ruleSet = "complexity",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "LongLine",
            ruleSet = "complexity",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "GlobalCoroutineUsage",
            ruleSet = "coroutines",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "RedundantSuspendModifier",
            ruleSet = "coroutines",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "SuspendFunWithCoroutineScopeReceiver",
            ruleSet = "coroutines",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "SleepInsteadOfDelay",
            ruleSet = "coroutines",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "InjectDispatcher",
            ruleSet = "coroutines",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "UnnecessaryAwait",
            ruleSet = "coroutines",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "BlockingMethodInNonBlockingContext",
            ruleSet = "coroutines",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "SuspendFunWithFlowReturnType",
            ruleSet = "coroutines",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "SuspendFunSwallowedCancellation",
            ruleSet = "coroutines",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "EmptyClassBlock",
            ruleSet = "empty-blocks",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "EmptyCatchBlock",
            ruleSet = "empty-blocks",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "EmptyDoWhileBlock",
            ruleSet = "empty-blocks",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "EmptyElseBlock",
            ruleSet = "empty-blocks",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "EmptyFinallyBlock",
            ruleSet = "empty-blocks",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "EmptyForBlock",
            ruleSet = "empty-blocks",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "EmptyFunctionBlock",
            ruleSet = "empty-blocks",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "EmptyIfBlock",
            ruleSet = "empty-blocks",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "EmptyInitBlock",
            ruleSet = "empty-blocks",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "EmptyKtFile",
            ruleSet = "empty-blocks",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "EmptyModule",
            ruleSet = "empty-blocks",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "EmptySecondaryConstructor",
            ruleSet = "empty-blocks",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "EmptyTryBlock",
            ruleSet = "empty-blocks",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "EmptyWhenBlock",
            ruleSet = "empty-blocks",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "EmptyWhileBlock",
            ruleSet = "empty-blocks",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "InstanceOfCheckForException",
            ruleSet = "exceptions",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "NotImplementedDeclaration",
            ruleSet = "exceptions",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "PrintStackTrace",
            ruleSet = "exceptions",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "RethrowCaughtException",
            ruleSet = "exceptions",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "ReturnFromFinally",
            ruleSet = "exceptions",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "SwallowedException",
            ruleSet = "exceptions",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "ThrowingExceptionFromFinally",
            ruleSet = "exceptions",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "ThrowingExceptionInMain",
            ruleSet = "exceptions",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "ThrowingExceptionsWithoutMessageOrCause",
            ruleSet = "exceptions",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "ThrowingNewInstanceOfSameException",
            ruleSet = "exceptions",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "TooGenericExceptionCaught",
            ruleSet = "exceptions",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "TooGenericExceptionThrown",
            ruleSet = "exceptions",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "UnreachableCatchBlock",
            ruleSet = "exceptions",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "BooleanPropertyNaming",
            ruleSet = "naming",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "ClassNaming",
            ruleSet = "naming",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "ConstructorParameterNaming",
            ruleSet = "naming",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "EnumEntryNameCase",
            ruleSet = "naming",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "EnumNaming",
            ruleSet = "naming",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "ForbiddenClassName",
            ruleSet = "naming",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "FunctionMaxLength",
            ruleSet = "naming",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "FunctionMinLength",
            ruleSet = "naming",
            activeByDefault = true,
            autoCorrectable = false,
        ),
    )
}

/** detekt rules by rule set (chunk B, 56 entries). */
public object DetektRuleChunkB {
    /** Entries in chunk B. */
    public val entries: List<DetektRuleDescriptor> = listOf(
        DetektRuleDescriptor(
            id = "FunctionNaming",
            ruleSet = "naming",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "FunctionParameterNaming",
            ruleSet = "naming",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "InvalidPackageDeclaration",
            ruleSet = "naming",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "MatchingDeclarationName",
            ruleSet = "naming",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "MemberNameEqualsClassName",
            ruleSet = "naming",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "NoNameShadowing",
            ruleSet = "naming",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "ObjectPropertyNaming",
            ruleSet = "naming",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "PackageNaming",
            ruleSet = "naming",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "TopLevelPropertyNaming",
            ruleSet = "naming",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "VariableMaxLength",
            ruleSet = "naming",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "VariableMinLength",
            ruleSet = "naming",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "VariableNaming",
            ruleSet = "naming",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "ArrayPrimitive",
            ruleSet = "performance",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "CouldBeSequence",
            ruleSet = "performance",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "ForEachOnRange",
            ruleSet = "performance",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "SpreadOperator",
            ruleSet = "performance",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "UnnecessaryTemporaryInstantiation",
            ruleSet = "performance",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "UnnecessaryPartOfBinaryExpression",
            ruleSet = "performance",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "AvoidReferentialEquality",
            ruleSet = "potential-bugs",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "CharArrayToStringCall",
            ruleSet = "potential-bugs",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "Deprecation",
            ruleSet = "potential-bugs",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "DontDowncastCollectionTypes",
            ruleSet = "potential-bugs",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "DoubleMutabilityForCollection",
            ruleSet = "potential-bugs",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "DuplicateCaseInWhenExpression",
            ruleSet = "potential-bugs",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "ElseCaseInsteadOfExhaustiveWhen",
            ruleSet = "potential-bugs",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "EqualsAlwaysReturnsTrueOrFalse",
            ruleSet = "potential-bugs",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "EqualsWithHashCodeExist",
            ruleSet = "potential-bugs",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "ExitOutsideMain",
            ruleSet = "potential-bugs",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "ExplicitGarbageCollectionCall",
            ruleSet = "potential-bugs",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "HasPlatformType",
            ruleSet = "potential-bugs",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "ImplicitDefaultLocale",
            ruleSet = "potential-bugs",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "ImplicitUnitReturnType",
            ruleSet = "potential-bugs",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "InvalidRange",
            ruleSet = "potential-bugs",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "IteratorHasNextCallsNextMethod",
            ruleSet = "potential-bugs",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "IteratorNotThrowingNoSuchElementException",
            ruleSet = "potential-bugs",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "LateinitUsage",
            ruleSet = "potential-bugs",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "MapGetWithNotNullAssertionOperator",
            ruleSet = "potential-bugs",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "MissingUseCall",
            ruleSet = "potential-bugs",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "MissingWhenCase",
            ruleSet = "potential-bugs",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "NullCheckOnMutableProperty",
            ruleSet = "potential-bugs",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "NullableToStringCall",
            ruleSet = "potential-bugs",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "RedundantElseInWhen",
            ruleSet = "potential-bugs",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "UnconditionalJumpStatementInLoop",
            ruleSet = "potential-bugs",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "UnnecessaryNotNullCheck",
            ruleSet = "potential-bugs",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "UnnecessaryNotNullOperator",
            ruleSet = "potential-bugs",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "UnnecessarySafeCall",
            ruleSet = "potential-bugs",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "UnreachableCode",
            ruleSet = "potential-bugs",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "UnsafeCallOnNullableType",
            ruleSet = "potential-bugs",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "UnsafeCast",
            ruleSet = "potential-bugs",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "UnusedUnaryOperator",
            ruleSet = "potential-bugs",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "UselessPostfixExpression",
            ruleSet = "potential-bugs",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "WrongEqualsTypeParameter",
            ruleSet = "potential-bugs",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "IgnoredReturnValue",
            ruleSet = "potential-bugs",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "UnnamedParameterUse",
            ruleSet = "potential-bugs",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "NullableBooleanCheck",
            ruleSet = "potential-bugs",
            activeByDefault = true,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "BracesOnIfStatements",
            ruleSet = "style",
            activeByDefault = true,
            autoCorrectable = true,
        ),
    )
}

/** detekt rules by rule set (chunk C, 56 entries). */
public object DetektRuleChunkC {
    /** Entries in chunk C. */
    public val entries: List<DetektRuleDescriptor> = listOf(
        DetektRuleDescriptor(
            id = "BracesOnWhenStatements",
            ruleSet = "style",
            activeByDefault = true,
            autoCorrectable = true,
        ),
        DetektRuleDescriptor(
            id = "CanBeNonNullable",
            ruleSet = "style",
            activeByDefault = true,
            autoCorrectable = true,
        ),
        DetektRuleDescriptor(
            id = "CascadeIf",
            ruleSet = "style",
            activeByDefault = true,
            autoCorrectable = true,
        ),
        DetektRuleDescriptor(
            id = "ClassOrdering",
            ruleSet = "style",
            activeByDefault = true,
            autoCorrectable = true,
        ),
        DetektRuleDescriptor(
            id = "CollapsibleIfStatements",
            ruleSet = "style",
            activeByDefault = true,
            autoCorrectable = true,
        ),
        DetektRuleDescriptor(
            id = "DataClassContainsFunctions",
            ruleSet = "style",
            activeByDefault = true,
            autoCorrectable = true,
        ),
        DetektRuleDescriptor(
            id = "DataClassShouldBeImmutable",
            ruleSet = "style",
            activeByDefault = true,
            autoCorrectable = true,
        ),
        DetektRuleDescriptor(
            id = "DestructuringDeclarationWithTooManyEntries",
            ruleSet = "style",
            activeByDefault = true,
            autoCorrectable = true,
        ),
        DetektRuleDescriptor(
            id = "DocumentationOverPrivateFunction",
            ruleSet = "style",
            activeByDefault = true,
            autoCorrectable = true,
        ),
        DetektRuleDescriptor(
            id = "DocumentationOverPrivateProperty",
            ruleSet = "style",
            activeByDefault = true,
            autoCorrectable = true,
        ),
        DetektRuleDescriptor(
            id = "ElseBlockBraces",
            ruleSet = "style",
            activeByDefault = true,
            autoCorrectable = true,
        ),
        DetektRuleDescriptor(
            id = "EqualsNullCall",
            ruleSet = "style",
            activeByDefault = true,
            autoCorrectable = true,
        ),
        DetektRuleDescriptor(
            id = "ExplicitCollectionElementAccessMethod",
            ruleSet = "style",
            activeByDefault = true,
            autoCorrectable = true,
        ),
        DetektRuleDescriptor(
            id = "ExplicitItLambdaParameter",
            ruleSet = "style",
            activeByDefault = true,
            autoCorrectable = true,
        ),
        DetektRuleDescriptor(
            id = "ExpressionBodySyntax",
            ruleSet = "style",
            activeByDefault = true,
            autoCorrectable = true,
        ),
        DetektRuleDescriptor(
            id = "ForbiddenAnnotation",
            ruleSet = "style",
            activeByDefault = true,
            autoCorrectable = true,
        ),
        DetektRuleDescriptor(
            id = "ForbiddenComment",
            ruleSet = "style",
            activeByDefault = true,
            autoCorrectable = true,
        ),
        DetektRuleDescriptor(
            id = "ForbiddenImport",
            ruleSet = "style",
            activeByDefault = true,
            autoCorrectable = true,
        ),
        DetektRuleDescriptor(
            id = "ForbiddenMethodCall",
            ruleSet = "style",
            activeByDefault = true,
            autoCorrectable = true,
        ),
        DetektRuleDescriptor(
            id = "ForbiddenSuppress",
            ruleSet = "style",
            activeByDefault = true,
            autoCorrectable = true,
        ),
        DetektRuleDescriptor(
            id = "FunctionOnlyReturningConstant",
            ruleSet = "style",
            activeByDefault = true,
            autoCorrectable = true,
        ),
        DetektRuleDescriptor(
            id = "GuardClause",
            ruleSet = "style",
            activeByDefault = true,
            autoCorrectable = true,
        ),
        DetektRuleDescriptor(
            id = "LoopWithTooManyJumpStatements",
            ruleSet = "style",
            activeByDefault = true,
            autoCorrectable = true,
        ),
        DetektRuleDescriptor(
            id = "MagicNumber",
            ruleSet = "style",
            activeByDefault = true,
            autoCorrectable = true,
        ),
        DetektRuleDescriptor(
            id = "MandatoryBracesIfStatements",
            ruleSet = "style",
            activeByDefault = true,
            autoCorrectable = true,
        ),
        DetektRuleDescriptor(
            id = "MandatoryBracesLoops",
            ruleSet = "style",
            activeByDefault = true,
            autoCorrectable = true,
        ),
        DetektRuleDescriptor(
            id = "MaxLineLength",
            ruleSet = "style",
            activeByDefault = true,
            autoCorrectable = true,
        ),
        DetektRuleDescriptor(
            id = "MayBeConst",
            ruleSet = "style",
            activeByDefault = true,
            autoCorrectable = true,
        ),
        DetektRuleDescriptor(
            id = "ModifierOrder",
            ruleSet = "style",
            activeByDefault = true,
            autoCorrectable = true,
        ),
        DetektRuleDescriptor(
            id = "MultilineLambdaItParameter",
            ruleSet = "style",
            activeByDefault = true,
            autoCorrectable = true,
        ),
        DetektRuleDescriptor(
            id = "MultilineRawStringIndentation",
            ruleSet = "style",
            activeByDefault = true,
            autoCorrectable = true,
        ),
        DetektRuleDescriptor(
            id = "NestedClassesVisibility",
            ruleSet = "style",
            activeByDefault = true,
            autoCorrectable = true,
        ),
        DetektRuleDescriptor(
            id = "NewLineAtEndOfFile",
            ruleSet = "style",
            activeByDefault = true,
            autoCorrectable = true,
        ),
        DetektRuleDescriptor(
            id = "NoTabs",
            ruleSet = "style",
            activeByDefault = true,
            autoCorrectable = true,
        ),
        DetektRuleDescriptor(
            id = "ObjectLiteralToLambda",
            ruleSet = "style",
            activeByDefault = true,
            autoCorrectable = true,
        ),
        DetektRuleDescriptor(
            id = "OptionalAbstractKeyword",
            ruleSet = "style",
            activeByDefault = true,
            autoCorrectable = true,
        ),
        DetektRuleDescriptor(
            id = "OptionalUnit",
            ruleSet = "style",
            activeByDefault = true,
            autoCorrectable = true,
        ),
        DetektRuleDescriptor(
            id = "PreferToOverPairSyntax",
            ruleSet = "style",
            activeByDefault = true,
            autoCorrectable = true,
        ),
        DetektRuleDescriptor(
            id = "ProtectedMemberInFinalClass",
            ruleSet = "style",
            activeByDefault = true,
            autoCorrectable = true,
        ),
        DetektRuleDescriptor(
            id = "RedundantExplicitType",
            ruleSet = "style",
            activeByDefault = true,
            autoCorrectable = true,
        ),
        DetektRuleDescriptor(
            id = "RedundantHigherOrderMapUsage",
            ruleSet = "style",
            activeByDefault = true,
            autoCorrectable = true,
        ),
        DetektRuleDescriptor(
            id = "RedundantVisibilityModifier",
            ruleSet = "style",
            activeByDefault = true,
            autoCorrectable = true,
        ),
        DetektRuleDescriptor(
            id = "ReturnCount",
            ruleSet = "style",
            activeByDefault = true,
            autoCorrectable = true,
        ),
        DetektRuleDescriptor(
            id = "SafeCast",
            ruleSet = "style",
            activeByDefault = true,
            autoCorrectable = true,
        ),
        DetektRuleDescriptor(
            id = "SerialVersionUIDInSerializableClass",
            ruleSet = "style",
            activeByDefault = true,
            autoCorrectable = true,
        ),
        DetektRuleDescriptor(
            id = "SpacingBetweenPackageAndImports",
            ruleSet = "style",
            activeByDefault = true,
            autoCorrectable = true,
        ),
        DetektRuleDescriptor(
            id = "ThrowsCount",
            ruleSet = "style",
            activeByDefault = true,
            autoCorrectable = true,
        ),
        DetektRuleDescriptor(
            id = "TrailingWhitespace",
            ruleSet = "style",
            activeByDefault = true,
            autoCorrectable = true,
        ),
        DetektRuleDescriptor(
            id = "UnderscoresInNumericLiterals",
            ruleSet = "style",
            activeByDefault = true,
            autoCorrectable = true,
        ),
        DetektRuleDescriptor(
            id = "UnnecessaryAbstractClass",
            ruleSet = "style",
            activeByDefault = true,
            autoCorrectable = true,
        ),
        DetektRuleDescriptor(
            id = "UnnecessaryAnnotationUseSiteTarget",
            ruleSet = "style",
            activeByDefault = true,
            autoCorrectable = true,
        ),
        DetektRuleDescriptor(
            id = "UnnecessaryApply",
            ruleSet = "style",
            activeByDefault = true,
            autoCorrectable = true,
        ),
        DetektRuleDescriptor(
            id = "UnnecessaryBackticks",
            ruleSet = "style",
            activeByDefault = true,
            autoCorrectable = true,
        ),
        DetektRuleDescriptor(
            id = "UnnecessaryInheritance",
            ruleSet = "style",
            activeByDefault = true,
            autoCorrectable = true,
        ),
        DetektRuleDescriptor(
            id = "UnnecessaryInnerClass",
            ruleSet = "style",
            activeByDefault = true,
            autoCorrectable = true,
        ),
        DetektRuleDescriptor(
            id = "UnnecessaryLet",
            ruleSet = "style",
            activeByDefault = true,
            autoCorrectable = true,
        ),
    )
}

/** detekt rules by rule set (chunk D, 39 entries). */
public object DetektRuleChunkD {
    /** Entries in chunk D. */
    public val entries: List<DetektRuleDescriptor> = listOf(
        DetektRuleDescriptor(
            id = "UnnecessaryParentheses",
            ruleSet = "style",
            activeByDefault = true,
            autoCorrectable = true,
        ),
        DetektRuleDescriptor(
            id = "UnnecessaryUnaryOperator",
            ruleSet = "style",
            activeByDefault = true,
            autoCorrectable = true,
        ),
        DetektRuleDescriptor(
            id = "UnnecessaryUseOfApply",
            ruleSet = "style",
            activeByDefault = true,
            autoCorrectable = true,
        ),
        DetektRuleDescriptor(
            id = "UntilInsteadOfRangeTo",
            ruleSet = "style",
            activeByDefault = true,
            autoCorrectable = true,
        ),
        DetektRuleDescriptor(
            id = "UnusedImport",
            ruleSet = "style",
            activeByDefault = true,
            autoCorrectable = true,
        ),
        DetektRuleDescriptor(
            id = "UnusedParameter",
            ruleSet = "style",
            activeByDefault = true,
            autoCorrectable = true,
        ),
        DetektRuleDescriptor(
            id = "UnusedPrivateClass",
            ruleSet = "style",
            activeByDefault = true,
            autoCorrectable = true,
        ),
        DetektRuleDescriptor(
            id = "UnusedPrivateFunction",
            ruleSet = "style",
            activeByDefault = true,
            autoCorrectable = true,
        ),
        DetektRuleDescriptor(
            id = "UnusedPrivateMember",
            ruleSet = "style",
            activeByDefault = true,
            autoCorrectable = true,
        ),
        DetektRuleDescriptor(
            id = "UnusedPrivateProperty",
            ruleSet = "style",
            activeByDefault = true,
            autoCorrectable = true,
        ),
        DetektRuleDescriptor(
            id = "UseAnyOrNoneInsteadOfFind",
            ruleSet = "style",
            activeByDefault = true,
            autoCorrectable = true,
        ),
        DetektRuleDescriptor(
            id = "UseArrayLiteralsInAnnotations",
            ruleSet = "style",
            activeByDefault = true,
            autoCorrectable = true,
        ),
        DetektRuleDescriptor(
            id = "UseCheckNotNull",
            ruleSet = "style",
            activeByDefault = true,
            autoCorrectable = true,
        ),
        DetektRuleDescriptor(
            id = "UseCheckOrError",
            ruleSet = "style",
            activeByDefault = true,
            autoCorrectable = true,
        ),
        DetektRuleDescriptor(
            id = "UseDataClass",
            ruleSet = "style",
            activeByDefault = true,
            autoCorrectable = true,
        ),
        DetektRuleDescriptor(
            id = "UseEmptyCounterpart",
            ruleSet = "style",
            activeByDefault = true,
            autoCorrectable = true,
        ),
        DetektRuleDescriptor(
            id = "UseFilterNotNull",
            ruleSet = "style",
            activeByDefault = true,
            autoCorrectable = true,
        ),
        DetektRuleDescriptor(
            id = "UseFirstOrNull",
            ruleSet = "style",
            activeByDefault = true,
            autoCorrectable = true,
        ),
        DetektRuleDescriptor(
            id = "UseIfEmptyOrIfBlank",
            ruleSet = "style",
            activeByDefault = true,
            autoCorrectable = true,
        ),
        DetektRuleDescriptor(
            id = "UseIsNullOrEmpty",
            ruleSet = "style",
            activeByDefault = true,
            autoCorrectable = true,
        ),
        DetektRuleDescriptor(
            id = "UseLet",
            ruleSet = "style",
            activeByDefault = true,
            autoCorrectable = true,
        ),
        DetektRuleDescriptor(
            id = "UseMaxOrMin",
            ruleSet = "style",
            activeByDefault = true,
            autoCorrectable = true,
        ),
        DetektRuleDescriptor(
            id = "UseOrEmpty",
            ruleSet = "style",
            activeByDefault = true,
            autoCorrectable = true,
        ),
        DetektRuleDescriptor(
            id = "UseRequire",
            ruleSet = "style",
            activeByDefault = true,
            autoCorrectable = true,
        ),
        DetektRuleDescriptor(
            id = "UseRequireNotNull",
            ruleSet = "style",
            activeByDefault = true,
            autoCorrectable = true,
        ),
        DetektRuleDescriptor(
            id = "UseShlOrShr",
            ruleSet = "style",
            activeByDefault = true,
            autoCorrectable = true,
        ),
        DetektRuleDescriptor(
            id = "UseSumOf",
            ruleSet = "style",
            activeByDefault = true,
            autoCorrectable = true,
        ),
        DetektRuleDescriptor(
            id = "UtilityClassWithPublicConstructor",
            ruleSet = "style",
            activeByDefault = true,
            autoCorrectable = true,
        ),
        DetektRuleDescriptor(
            id = "VarCouldBeVal",
            ruleSet = "style",
            activeByDefault = true,
            autoCorrectable = true,
        ),
        DetektRuleDescriptor(
            id = "WildcardImport",
            ruleSet = "style",
            activeByDefault = true,
            autoCorrectable = true,
        ),
        DetektRuleDescriptor(
            id = "AbsentOrWrongFileLicense",
            ruleSet = "comments",
            activeByDefault = false,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "CommentOverPrivateFunction",
            ruleSet = "comments",
            activeByDefault = false,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "CommentOverPrivateProperty",
            ruleSet = "comments",
            activeByDefault = false,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "DeprecatedBlockTag",
            ruleSet = "comments",
            activeByDefault = false,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "EndOfSentenceFormat",
            ruleSet = "comments",
            activeByDefault = false,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "OutdatedDocumentation",
            ruleSet = "comments",
            activeByDefault = false,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "UndocumentedPublicClass",
            ruleSet = "comments",
            activeByDefault = false,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "UndocumentedPublicFunction",
            ruleSet = "comments",
            activeByDefault = false,
            autoCorrectable = false,
        ),
        DetektRuleDescriptor(
            id = "UndocumentedPublicProperty",
            ruleSet = "comments",
            activeByDefault = false,
            autoCorrectable = false,
        ),
    )
}

/** detekt rules by rule set: full catalog aggregated from 4 chunk(s). */
public object DetektRuleCatalog {
    /** Every catalog entry, in declaration order. */
    public val entries: List<DetektRuleDescriptor> =
        DetektRuleChunkA.entries + DetektRuleChunkB.entries + DetektRuleChunkC.entries + DetektRuleChunkD.entries

    /** Number of entries in the catalog. */
    public val size: Int get() = entries.size
}

/** Descriptor of a detekt rule. */
public data class DetektRuleDescriptor(
    public val id: String,
    public val ruleSet: String,
    public val activeByDefault: Boolean,
    public val autoCorrectable: Boolean,
) {
    init {
        require(id.isNotBlank()) { "DetektRuleDescriptor.id must not be blank" }
    }

    /** YAML snippet enabling this rule. */
    public fun yamlSnippet(): String = "  $id:\n    active: true"
}

/** Lookups over the detekt rule catalog. */
public object DetektRules {
    /** Descriptor by rule id, or null. */
    public fun byId(id: String): DetektRuleDescriptor? =
        DetektRuleCatalog.entries.firstOrNull { descriptor -> descriptor.id == id }

    /** Rules of one rule set. */
    public fun ofRuleSet(ruleSet: String): List<DetektRuleDescriptor> =
        DetektRuleCatalog.entries.filter { descriptor -> descriptor.ruleSet == ruleSet }

    /** Distinct rule sets, sorted. */
    public fun ruleSets(): List<String> =
        DetektRuleCatalog.entries.map { descriptor -> descriptor.ruleSet }.distinct().sorted()

    /** True when [id] is a known rule. */
    public fun isKnown(id: String): Boolean = byId(id) != null
}
