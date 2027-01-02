package ma.siyana;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.spi.ToolProvider;
import org.junit.jupiter.api.Test;

class ModuleArchitectureTest {
    private static final Pattern MODULE_DEPENDENCY =
            Pattern.compile(
                    "^\\s+ma\\.siyana\\.(\\w+)\\.\\S+\\s+->\\s+(ma\\.siyana\\.(\\w+)\\.\\S+)\\s+.*$");
    private static final Set<String> MODULE_EXPORTS =
            Set.of(
                    "ma.siyana.assets.Machines",
                    "ma.siyana.identity.Accounts",
                    "ma.siyana.identity.AuditTrail",
                    "ma.siyana.identity.Role",
                    "ma.siyana.identity.SessionService",
                    "ma.siyana.identity.SessionService$Rejected",
                    "ma.siyana.sync.WorkOrderProjection",
                    "ma.siyana.sync.WorkReports",
                    "ma.siyana.sync.WorkReports$Report",
                    "ma.siyana.workorders.WorkOrderReportAccess",
                    "ma.siyana.workorders.PreventiveWorkOrders");

    @Test
    void NFRQUAL01_crossModuleDependenciesUseOnlyExportedTypes() {
        var output = new StringWriter();
        var errors = new StringWriter();
        int result =
                ToolProvider.findFirst("jdeps")
                        .orElseThrow()
                        .run(
                                new PrintWriter(output),
                                new PrintWriter(errors),
                                "-verbose:class",
                                "-filter:none",
                                "target/classes");
        assertThat(result).withFailMessage(errors.toString()).isZero();

        var moduleDependencies =
                output.toString()
                        .lines()
                        .map(MODULE_DEPENDENCY::matcher)
                        .filter(Matcher::matches)
                        .toList();
        assertThat(moduleDependencies).as("compiled dependencies within Siyana").isNotEmpty();
        var violations =
                moduleDependencies.stream()
                        .filter(dependency -> !dependency.group(1).equals(dependency.group(3)))
                        .filter(dependency -> !MODULE_EXPORTS.contains(dependency.group(2)))
                        .map(dependency -> dependency.group().strip())
                        .toList();
        assertThat(violations).as("dependencies on another module's internal types").isEmpty();
    }
}
