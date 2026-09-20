package com.yanxi.boot;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.Dependency;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;

/**
 * 模块边界规则（计划书 32 章「模块纪律」，CI 强制）：
 * 1) 任何模块的 internal 包禁止被其他模块访问——跨模块只能走对方 api 包；
 * 2) 共享内核 com.yanxi.common 不得反向依赖任何业务模块。
 * Phase 0 建立规则与作用对象；随真实代码增长逐步收紧（如 Mapper/表访问约束）。
 */
@AnalyzeClasses(packages = "com.yanxi", importOptions = ImportOption.DoNotIncludeTests.class)
class ModuleBoundaryArchTest {

    @ArchTest
    static final ArchRule INTERNAL_CLASSES_ONLY_ACCESSED_BY_SAME_MODULE = noClasses()
            .should(new ArchCondition<>("访问其他模块的 internal 类（跨模块只允许走 api 包）") {
                @Override
                public void check(JavaClass accessor, ConditionEvents events) {
                    for (Dependency dependency : accessor.getDirectDependenciesFromSelf()) {
                        JavaClass target = dependency.getTargetClass();
                        if (isInternal(target) && !moduleOf(accessor).equals(moduleOf(target))) {
                            events.add(SimpleConditionEvent.violated(
                                    accessor, dependency.getDescription() + " —— 跨模块访问 internal"));
                        }
                    }
                }
            });

    @ArchTest
    static final ArchRule COMMON_KERNEL_SHALL_NOT_DEPEND_ON_BUSINESS_MODULES = noClasses()
            .that()
            .resideInAPackage("com.yanxi.common..")
            .should()
            .dependOnClassesThat(new DescribedPredicate<>("其他 YanXi 模块") {
                @Override
                public boolean test(JavaClass input) {
                    String pkg = input.getPackageName();
                    return pkg.startsWith("com.yanxi.") && !pkg.startsWith("com.yanxi.common");
                }
            });

    /** 包名形如 com.yanxi.&lt;module&gt;.internal[..]，视为模块内部实现 */
    private static boolean isInternal(JavaClass clazz) {
        String[] parts = clazz.getPackageName().split("\\.");
        return parts.length >= 4 && "internal".equals(parts[3]);
    }

    /** 提取模块名：com.yanxi.&lt;module&gt;.… → &lt;module&gt; */
    private static String moduleOf(JavaClass clazz) {
        String[] parts = clazz.getPackageName().split("\\.");
        return parts.length >= 3 ? parts[2] : "";
    }
}
