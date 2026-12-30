package `in`.folio.documents

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONObject

@Composable internal fun Brand(compact:Boolean=false,light:Boolean=false) {
    val color=if(light)Color.White else MaterialTheme.colorScheme.onSurface
    Column {
        Text("folio.",fontSize=if(compact)32.sp else 56.sp,fontWeight=FontWeight.ExtraBold,letterSpacing=if(compact)(-2.5).sp else (-4.5).sp,color=color,lineHeight=if(compact)35.sp else 60.sp)
        if(!compact)Text("PREMIUM DOCUMENT SERVICES",style=MaterialTheme.typography.labelSmall,color=if(light)Platinum else MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
@Composable internal fun Eyebrow(t:String){Text(t.uppercase(),style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant)}
@Composable internal fun Muted(t:String,modifier:Modifier=Modifier){Text(t,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant,modifier=modifier)}
@Composable internal fun PageTitle(t:String,sub:String=""){Text(t,style=MaterialTheme.typography.headlineLarge);if(sub.isNotBlank())Muted(sub)}
@Composable internal fun Panel(modifier:Modifier=Modifier,content:@Composable ColumnScope.()->Unit){
    Surface(modifier=modifier.fillMaxWidth(),shape=MaterialTheme.shapes.medium,color=MaterialTheme.colorScheme.surface,border=androidx.compose.foundation.BorderStroke(1.dp,MaterialTheme.colorScheme.outlineVariant)){
        Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp),content=content)
    }
}
@Composable internal fun Primary(t:String,enabled:Boolean=true,onClick:()->Unit){Button(onClick=onClick,enabled=enabled,modifier=Modifier.fillMaxWidth().heightIn(min=48.dp),shape=RoundedCornerShape(9.dp)){Text(t)}}
@Composable internal fun Secondary(t:String,enabled:Boolean=true,onClick:()->Unit){OutlinedButton(onClick=onClick,enabled=enabled,modifier=Modifier.fillMaxWidth().heightIn(min=46.dp),shape=RoundedCornerShape(9.dp),border=androidx.compose.foundation.BorderStroke(1.dp,MaterialTheme.colorScheme.outlineVariant)){Text(t)}}
@Composable internal fun Notice(text:String,error:Boolean=false) { Surface(shape=RoundedCornerShape(9.dp),color=if(error)MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceVariant,modifier=Modifier.fillMaxWidth()){Text(text,Modifier.padding(12.dp),style=MaterialTheme.typography.bodySmall,color=if(error)MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurfaceVariant)} }
@Composable internal fun StatusChip(status:String,overdue:Boolean=false){
    val scheme=MaterialTheme.colorScheme
    val (bg,fg)=when {overdue -> scheme.errorContainer to scheme.onErrorContainer;status in listOf("Closed","Paid")->scheme.secondaryContainer to scheme.onSecondaryContainer;status in listOf("Ready","Payment review")->Color(0xFFF4EBDC) to Color(0xFF76501F);else->scheme.surfaceVariant to scheme.onSurfaceVariant}
    Surface(color=bg,shape=RoundedCornerShape(30.dp)){Text(status,Modifier.padding(horizontal=9.dp,vertical=5.dp),color=fg,style=MaterialTheme.typography.labelSmall,letterSpacing=0.sp)}
}
@Composable internal fun Field(label:String,value:String,onChange:(String)->Unit,modifier:Modifier=Modifier,type:KeyboardType=KeyboardType.Text,password:Boolean=false,multi:Boolean=false){
    OutlinedTextField(value=value,onValueChange=onChange,modifier=modifier.fillMaxWidth(),label={Text(label)},singleLine=!multi,minLines=if(multi)3 else 1,shape=RoundedCornerShape(9.dp),
        keyboardOptions=KeyboardOptions(keyboardType=type),visualTransformation=if(password)PasswordVisualTransformation() else VisualTransformation.None)
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable internal fun Choice(label:String,value:String,options:List<Pair<String,String>>,onChange:(String)->Unit){
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded=expanded,onExpandedChange={expanded=it}) {
        OutlinedTextField(value=options.firstOrNull{it.first==value}?.second?:value,onValueChange={},readOnly=true,singleLine=true,
            modifier=Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable,true).fillMaxWidth(),label={Text(label)},trailingIcon={ExposedDropdownMenuDefaults.TrailingIcon(expanded)},shape=RoundedCornerShape(9.dp))
        ExposedDropdownMenu(expanded=expanded,onDismissRequest={expanded=false}) {
            options.forEach{(key,name)->DropdownMenuItem(text={Text(name)},onClick={onChange(key);expanded=false})}
        }
    }
}
@Composable internal fun Check(label:String,checked:Boolean,onChange:(Boolean)->Unit){
    Row(Modifier.fillMaxWidth().clickable{onChange(!checked)}.padding(vertical=2.dp),verticalAlignment=Alignment.CenterVertically){Checkbox(checked=checked,onCheckedChange=null);Spacer(Modifier.width(12.dp));Text(label,style=MaterialTheme.typography.bodyMedium)}
}
@Composable internal fun AttachmentPicker(files:List<Uri>,onChange:(List<Uri>)->Unit,report:(String)->Unit,label:String="Supporting proof (optional)"){
    val picker=rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()){uris->if(uris.size>3)report("Maximum three files.") else if(uris.isNotEmpty())onChange(uris)}
    Eyebrow(label)
    Secondary(if(files.isEmpty()) "Choose files" else "${files.size} selected · Change"){picker.launch(arrayOf("application/pdf","image/jpeg","image/png"))}
    if(files.isNotEmpty()) TextButton(onClick={onChange(emptyList())}){Text("Clear selection")}
    Muted("PDF, JPG or PNG · Up to 3 files, 2 MB each")
}
@Composable internal fun AttachmentList(files:List<JSONObject>,vm:FolioViewModel){
    var pending by remember { mutableStateOf<JSONObject?>(null) }
    val saver=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")){uri->if(uri!=null)pending?.let{vm.download(uri,it)};pending=null}
    files.forEach{file->OutlinedButton(onClick={pending=file;saver.launch(file.str("name").ifBlank{"document"})},modifier=Modifier.fillMaxWidth()){
        FolioIcon("jobs",MaterialTheme.colorScheme.onSurface,Modifier.size(17.dp));Spacer(Modifier.width(8.dp));Text(file.str("name"),modifier=Modifier.weight(1f),maxLines=1,overflow=TextOverflow.Ellipsis);Text("Save")
    }}
}
@Composable internal fun FolioIcon(name:String,tint:Color=MaterialTheme.colorScheme.onSurface,modifier:Modifier=Modifier.size(23.dp)){
    Canvas(modifier) {
        val sx=size.width/24f;val sy=size.height/24f
        fun line(x:Float,y:Float,x2:Float,y2:Float)=drawLine(tint,Offset(x*sx,y*sy),Offset(x2*sx,y2*sy),strokeWidth=1.7f*sx,cap=StrokeCap.Round)
        fun rect(x:Float,y:Float,w:Float,h:Float){drawRect(tint,Offset(x*sx,y*sy),Size(w*sx,h*sy),style=Stroke(1.6f*sx))}
        fun circle(x:Float,y:Float,r:Float){drawCircle(tint,r*sx,Offset(x*sx,y*sy),style=Stroke(1.7f*sx))}
        when(name){
            "home"->{line(3f,10f,12f,3f);line(12f,3f,21f,10f);line(4f,10f,4f,21f);line(20f,10f,20f,21f);line(4f,21f,20f,21f);rect(9f,14f,6f,7f)}
            "plus","new"->{line(12f,4f,12f,20f);line(4f,12f,20f,12f)}
            "clock","monitor"->{circle(12f,12f,9f);line(12f,7f,12f,12f);line(12f,12f,16f,15f)}
            "people","team"->{circle(8f,8f,3f);circle(17f,9f,2.5f);line(2f,20f,3f,15f);line(3f,15f,13f,15f);line(13f,15f,14f,20f);line(16f,15f,20f,15f);line(20f,15f,22f,20f)}
            "user","account"->{circle(12f,8f,4f);line(4f,21f,4f,18f);line(4f,18f,8f,15f);line(8f,15f,16f,15f);line(16f,15f,20f,18f);line(20f,18f,20f,21f)}
            "courts"->{line(3f,8f,12f,3f);line(12f,3f,21f,8f);line(4f,10f,20f,10f);for(x in listOf(6f,12f,18f))line(x,10f,x,19f);line(3f,21f,21f,21f)}
            "back"->{line(14f,5f,7f,12f);line(7f,12f,14f,19f)}
            "refresh"->{circle(12f,12f,8f);line(18f,4f,21f,8f);line(21f,8f,16f,8f)}
            else->{rect(5f,3f,14f,18f);line(8f,8f,16f,8f);line(8f,12f,16f,12f);line(8f,16f,13f,16f)}
        }
    }
}
@Composable internal fun DocumentMark(modifier:Modifier=Modifier){
    Canvas(modifier){
        val s=size.width/80f;val h=size.height/85f;val c=Color(0xFF9DA1A3)
        drawRect(c,Offset(5*s,18*h),Size(49*s,62*h),style=Stroke(1.5f*s));drawRect(Obsidian,Offset(20*s,5*h),Size(49*s,62*h))
        drawRect(c,Offset(20*s,5*h),Size(49*s,62*h),style=Stroke(1.5f*s))
        listOf(20f,30f,40f).forEachIndexed{i,y->drawLine(c,Offset(31*s,y*h),Offset((if(i==2)49f else 57f)*s,y*h),strokeWidth=1.5f*s)}
    }
}
