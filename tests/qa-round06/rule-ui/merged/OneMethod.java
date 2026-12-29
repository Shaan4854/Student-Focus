import org.junit.runner.*;
public class OneMethod {public static void main(String[] args)throws Exception{Result r=new JUnitCore().run(Request.method(Class.forName(args[0]),args[1]));for(var failure:r.getFailures())System.out.println(failure.getTrace());System.out.println("CHECKS "+r.getRunCount()+" FAILURES "+r.getFailureCount());System.exit(r.wasSuccessful()?0:1);}}
