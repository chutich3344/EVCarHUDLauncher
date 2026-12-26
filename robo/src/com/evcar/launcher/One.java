package com.evcar.launcher;
public class One { public static void main(String[] a){ org.junit.runner.Result r=new org.junit.runner.JUnitCore().run(org.junit.runner.Request.method(UiTest.class,a[0])); for(Object f:r.getFailures()) System.out.println(((org.junit.runner.notification.Failure)f).getTrace()); System.out.println("run "+r.getRunCount()+" fail "+r.getFailureCount()); System.exit(0);} }
