source env.sh
java -cp $B/r8.jar com.android.tools.r8.D8 --release --lib $B/android.jar --min-api 28 --output out/lib $deps
