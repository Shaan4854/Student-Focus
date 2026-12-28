package org.focusqa.fixture;
public final class Fixture extends android.app.Activity {
    @Override public void onCreate(android.os.Bundle state){
        super.onCreate(state);
        android.widget.TextView v=new android.widget.TextView(this);v.setText("Study Test Fixture: harmless app for an opt-in local rule.");setContentView(v);
    }
}
