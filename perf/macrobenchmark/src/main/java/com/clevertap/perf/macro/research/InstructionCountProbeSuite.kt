package com.clevertap.perf.macro.research

import com.clevertap.perf.macro.farm.FarmSetupTest
import org.junit.runner.RunWith
import org.junit.runners.Suite

/**
 * RESEARCH: FarmSetupTest (phone facts, install all builds incl. the planted one), then
 * InstructionCountProbe. Needs the test APK built with the planted build bundled (farm.sh build).
 */
@RunWith(Suite::class)
@Suite.SuiteClasses(FarmSetupTest::class, InstructionCountProbe::class)
class InstructionCountProbeSuite
