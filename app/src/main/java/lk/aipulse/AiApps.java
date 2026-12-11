package lk.aipulse;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import java.util.ArrayList;
final class AiApps {
 static final String[][] APPS={{"Claude","com.anthropic.claude"},{"ChatGPT","com.openai.chatgpt"},{"Gemini","com.google.android.apps.bard"},{"Microsoft Copilot","com.microsoft.copilot"},{"Perplexity","ai.perplexity.app.android"},{"Poe","com.poe.android"},{"Grok","ai.x.grok"},{"DeepSeek","com.deepseek.chat"},{"Character AI","ai.character.app"},{"Meta AI","com.facebook.stella"},{"Mistral Le Chat","ai.mistral.chat"},{"Qwen","ai.qwenlm.chat.android"},{"NotebookLM","com.google.android.apps.labs.language.tailwind"}};
 static ArrayList<String[]> installed(Context c){ArrayList<String[]> list=new ArrayList<>();for(String[] a:APPS){try{c.getPackageManager().getApplicationInfo(a[1],0);list.add(a);}catch(PackageManager.NameNotFoundException ignored){}}return list;}
 static boolean open(Context c,String pkg){Intent i=c.getPackageManager().getLaunchIntentForPackage(pkg);if(i==null)return false;try{c.startActivity(i);return true;}catch(Exception e){return false;}}
}
