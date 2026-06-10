package com.callparser.parser;

import com.callparser.db.DatabaseManager;
import com.callparser.filter.PackageFilter;
import com.callparser.discovery.ClassEntry;
import org.objectweb.asm.*;

public class ClassFileParser {
    private final DatabaseManager db;
    private final PackageFilter filter;

    public ClassFileParser(DatabaseManager db, PackageFilter filter) {
        this.db = db;
        this.filter = filter;
    }

    public void parse(ClassEntry entry) throws Exception {
        ClassReader reader = new ClassReader(entry.bytes());
        reader.accept(new ClassVisitor(Opcodes.ASM9) {
            private String callerClassName;

            @Override
            public void visit(int version, int access, String name, String signature,
                            String superName, String[] interfaces) {
                callerClassName = name.replace('/', '.');
            }

            @Override
            public MethodVisitor visitMethod(int access, String name, String descriptor,
                                           String signature, String[] exceptions) {
                if (callerClassName == null) return null;
                boolean callerInternal = filter.isInternal(callerClassName);

                try {
                    int callerClassId = db.findOrCreateClass(callerClassName, entry.sourceJar(), callerInternal);
                    int callerMethodId = db.findOrCreateMethod(callerClassId, name, descriptor);

                    return new MethodVisitor(Opcodes.ASM9) {
                        private int currentLine = -1;

                        @Override
                        public void visitLineNumber(int line, org.objectweb.asm.Label start) {
                            currentLine = line;
                        }

                        @Override
                        public void visitMethodInsn(int opcode, String owner, String mName,
                                                  String mDescriptor, boolean isInterface) {
                            try {
                                String calleeClassName = owner.replace('/', '.');
                                boolean calleeInternal = filter.isInternal(calleeClassName);

                                int calleeClassId = db.findOrCreateClass(calleeClassName, null, calleeInternal);
                                int calleeMethodId = db.findOrCreateMethod(calleeClassId, mName, mDescriptor);
                                db.insertCall(callerMethodId, calleeMethodId,
                                    currentLine > 0 ? currentLine : null);
                            } catch (Exception e) {
                                System.err.println("Error recording call: " + e.getMessage());
                            }
                        }
                    };
                } catch (Exception e) {
                    System.err.println("Error processing method " + name + ": " + e.getMessage());
                    return null;
                }
            }
        }, 0);
    }
}
