import org.junit.platform.engine.discovery.DiscoverySelectors;
import org.junit.platform.engine.support.descriptor.MethodSource;
import org.junit.platform.launcher.TagFilter;
import org.junit.platform.launcher.core.LauncherDiscoveryRequestBuilder;
import org.junit.platform.launcher.core.LauncherFactory;

/** Discovery only: does not invoke Launcher.execute or connect to a database. */
class DiscoveryProbe {
    public static void main(String[] args) {
        var builder = LauncherDiscoveryRequestBuilder.request()
                .selectors(DiscoverySelectors.selectPackage("Travel_Planner.Travel_Planner"));
        if (args[0].equals("mysql")) builder.filters(TagFilter.includeTags("mysql-integration"));
        else if (args[0].equals("manual")) builder.filters(TagFilter.includeTags("manual-smtp"));
        else builder.filters(TagFilter.excludeTags("mysql-integration", "manual-smtp", "e2e"));
        var plan = LauncherFactory.create().discover(builder.build());
        for (var root : plan.getRoots()) {
            for (var id : plan.getDescendants(root)) {
                if (id.getSource().orElse(null) instanceof MethodSource source) {
                    System.out.println(source.getClassName() + "\t" + source.getMethodName()
                            + "\t" + id.isTest() + "\t" + id.isContainer());
                }
            }
        }
    }
}
