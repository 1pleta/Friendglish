using System;
using System.IO;
using System.Linq;
using System.Windows;
using System.Windows.Controls;
using System.Windows.Controls.Primitives;
using System.Windows.Ink;
using System.Windows.Input;
using System.Windows.Threading;
using System.Collections.Generic;
using System.Windows.Media;

namespace Friendglish;
public partial class Shell {
    Sentence lesson;
    InkCanvas paper;
    TextBox translation;
    Button revealButton;
    StackPanel inkTools;
    string pen="#202020";
    double penSize=3;
    bool erasing,draftDirty;
    readonly DispatcherTimer draftTimer=new(){Interval=TimeSpan.FromMilliseconds(350)};
    void QueueDraft(){
        draftDirty=true;draftTimer.Stop();draftTimer.Start();
    }
    void CaptureDraft(){
        if(lesson!=null&&translation!=null&&paper!=null)
            P.Draft=new LessonDraft(store.HintId(lesson),translation.Text,Encode(paper.Strokes));
    }
    void FlushDraft(){
        draftTimer.Stop();if(!draftDirty)return;
        CaptureDraft();if(store.Save())draftDirty=false;else footer.Text=store.Notice;
    }
    static string Encode(StrokeCollection strokes){
        if(strokes.Count==0)return "";using var stream=new MemoryStream();strokes.Save(stream);return Convert.ToBase64String(stream.ToArray());
    }
    static StrokeCollection Decode(string encoded){
        if(string.IsNullOrEmpty(encoded))return new();
        try{using var stream=new MemoryStream(Convert.FromBase64String(encoded));return new StrokeCollection(stream);}
        catch(Exception e)when(e is FormatException or ArgumentException or IOException or System.Runtime.InteropServices.COMException){return new();}
    }
    void SelectLesson(Sentence s){
        lesson=s;paper=null;translation=null;erasing=false;
    }
    void Learn(){
        if(P.FirstLesson==default)P.FirstLesson=DateTime.Today;
        if(lesson==null)SelectLesson(store.Next());
        if(lesson==null){page.Children.Add(Card(Txt(store.Story.CompletionText,22,true)));return;}
        var ids=lesson.Id.Split('-');P.PendingSize=int.Parse(ids[1])-int.Parse(ids[0])+1;Save();
        var saved=P.Draft?.Key==store.HintId(lesson)?P.Draft:null;
        var heading=new DockPanel();hintCounter=Txt("",13,false,"Muted");RefreshHints();DockPanel.SetDock(hintCounter,Dock.Right);heading.Children.Add(hintCounter);
        heading.Children.Add(Txt("YOUR LITTLE LESSON",12,false,"Muted"));page.Children.Add(Gap(heading));
        var phrase=Txt("",25,true);AddWords(phrase);page.Children.Add(Gap(Card(phrase,"Lavender"),8));
        var help=new DockPanel();magnifier=Btn("",()=>{CloseWord();SetMagnifier(!magnifying);});SetMagnifier(false);DockPanel.SetDock(magnifier,Dock.Right);help.Children.Add(magnifier);
        help.Children.Add(Txt("Включи лупу и нажми на слово, чтобы узнать его перевод.",13,false,"Muted"));page.Children.Add(Gap(help));
        var columns=new Grid();
        columns.ColumnDefinitions.Add(new ColumnDefinition());columns.ColumnDefinitions.Add(new ColumnDefinition{Width=new GridLength(14)});columns.ColumnDefinitions.Add(new ColumnDefinition());
        var left=new StackPanel();var right=new StackPanel();Grid.SetColumn(right,2);columns.Children.Add(left);columns.Children.Add(right);page.Children.Add(columns);
        left.Children.Add(Gap(Txt("Как ты понимаешь этот отрывок?",15,true),6));
        translation=new TextBox{Text=saved?.Text??"",Height=210,AcceptsReturn=true,VerticalScrollBarVisibility=ScrollBarVisibility.Auto,TextWrapping=TextWrapping.Wrap,MaxLength=4000};
        System.Windows.Automation.AutomationProperties.SetName(translation,"Твой перевод");translation.TextChanged+=(_,__)=>QueueDraft();left.Children.Add(Gap(translation,8));
        revealButton=Btn("Показать перевод",Finish,"Accent");left.Children.Add(revealButton);
        right.Children.Add(Gap(Txt("Нарисуй эту сцену",15,true),6));
        paper=new InkCanvas{Background=Brushes.White,Height=210,Strokes=Decode(saved?.Ink),ClipToBounds=true,Focusable=true};
        paper.Strokes.StrokesChanged+=(_,__)=>QueueDraft();
        paper.PreviewMouseDown+=(_,__)=>paper.Focus();
        paper.PreviewKeyDown+=(_,e)=>{if(e.Key==Key.Z&&Keyboard.Modifiers==ModifierKeys.Control){UndoStroke();e.Handled=true;}};
        right.Children.Add(Gap(paper,6));inkTools=new StackPanel();right.Children.Add(inkTools);BuildInkTools(inkTools);
    }
    void UndoStroke(){if(paper.Strokes.Count>0)paper.Strokes.RemoveAt(paper.Strokes.Count-1);}
    void BuildInkTools(StackPanel container){
        var colors=new WrapPanel();var tools=new WrapPanel();var sizes=new WrapPanel();
        var selectors=new List<Action>();
        void Refresh(){
            paper.EditingMode=erasing?InkCanvasEditingMode.EraseByStroke:InkCanvasEditingMode.Ink;
            paper.DefaultDrawingAttributes=new DrawingAttributes{Color=(Color)ColorConverter.ConvertFromString(pen),Width=penSize,Height=penSize,FitToCurve=true};
            foreach(var update in selectors)update();
        }
        void Choice(WrapPanel row,object label,string hint,Action select,Func<bool> active){
            var button=Btn(label,()=>{select();Refresh();});button.ToolTip=hint;button.Padding=new Thickness(5,3,5,3);
            System.Windows.Automation.AutomationProperties.SetName(button,hint);
            var border=new Border{Child=button,BorderThickness=new Thickness(2),CornerRadius=new CornerRadius(7),Margin=new Thickness(1)};
            selectors.Add(()=>border.BorderBrush=active()?Brush("Ink"):Brushes.Transparent);row.Children.Add(border);
        }
        foreach(var color in new[]{"#202020","#D75A50","#ECA34E","#E2CF48","#64A575","#528BCB","#A58ABD"}){
            var dot=new Border{Width=17,Height=17,Background=Brush(color),CornerRadius=new CornerRadius(9)};
            Choice(colors,dot,"Цвет "+color,()=>{pen=color;erasing=false;},()=>!erasing&&pen==color);
        }
        var undo=Btn("↶ Отмена",UndoStroke);undo.Padding=new Thickness(7,4,7,4);tools.Children.Add(undo);
        Choice(tools,"Ластик","Ластик",()=>erasing=!erasing,()=>erasing);
        var clear=Btn("Очистить",()=>paper.Strokes.Clear());clear.Padding=undo.Padding;tools.Children.Add(clear);
        foreach(double size in new[]{2d,3d,6d}){
            var dot=new Border{Width=size+3,Height=size+3,CornerRadius=new CornerRadius(5),Background=Brush("Ink")};
            Choice(sizes,dot,"Кисть "+size,()=>{penSize=size;erasing=false;},()=>!erasing&&penSize==size);
        }
        tools.Children.Add(sizes);container.Children.Add(colors);container.Children.Add(tools);Refresh();
    }
    void Finish(){
        if(lesson==null||paper==null)return;
        draftTimer.Stop();CaptureDraft();var answer=P.Draft;var completed=lesson;
        if(!store.Finish(completed,answer.Text,answer.Ink)){footer.Text=store.Notice;return;}
        draftDirty=false;
        SetMagnifier(false);CloseWord();((FrameworkElement)magnifier.Parent).Visibility=Visibility.Collapsed;
        hintCounter.Visibility=Visibility.Collapsed;
        translation.IsReadOnly=true;
        paper.EditingMode=InkCanvasEditingMode.None;
        paper.IsHitTestVisible=false;paper.Focusable=false;
        revealButton.Visibility=inkTools.Visibility=Visibility.Collapsed;
        SelectLesson(null);
        var reference=new StackPanel();
        reference.Children.Add(Gap(Txt("Эталонный перевод",15,true),5));
        reference.Children.Add(Txt(completed.Ru,17));
        page.Children.Add(Gap(Card(reference)));
        page.Children.Add(Txt($"Прогресс истории · {P.Position} из {store.Story.Sentences.Length} предложений"));
        page.Children.Add(Gap(new ProgressBar{Maximum=store.Story.Sentences.Length,Value=P.Position,Height=6,Foreground=Brush("Accent")}));
        if(store.Complete)page.Children.Add(Gap(Card(Txt(store.Story.CompletionText,19,true))));
        else page.Children.Add(Gap(Btn(Themed("Хочу ещё!","Едем дальше!","CONTINUE"),()=>{P.Bonus=true;Navigate("Learn");},"Accent")));
        page.Children.Add(Btn(Themed("На сегодня хватит","В гараж","EXIT SESSION"),()=>Navigate("Home")));
    }
    void Notebook(){
        page.Children.Add(Gap(Txt("My little notebook",29,true),4));page.Children.Add(Gap(Txt("Слова, рисунки и маленькие воспоминания.",14,false,"Muted"),14));
        var entries=store.Sentences.Where(s=>P.Reviews.ContainsKey(s.Id)).OrderBy(s=>int.TryParse(s.Id.Split('-')[0],out int id)?id:int.MaxValue).ToList();
        var gallery=new UniformGrid{Columns=2};
        foreach(var s in entries.Where(s=>!string.IsNullOrEmpty(P.Reviews[s.Id].Drawing))){
            var card=new StackPanel();var strokes=Decode(P.Reviews[s.Id].Drawing);
            var view=new Viewbox{Height=78,Stretch=Stretch.Uniform};var bounds=strokes.GetBounds();
            if(!bounds.IsEmpty){strokes.Transform(new Matrix(1,0,0,1,-bounds.X,-bounds.Y),false);view.Child=new InkPresenter{Width=Math.Max(4,bounds.Width),Height=Math.Max(4,bounds.Height),Strokes=strokes};}
            card.Children.Add(view);card.Children.Add(Txt(s.En,14));var b=Btn(card,()=>Reopen(s),"Paper");b.Margin=new Thickness(2,0,3,6);b.ToolTip="Открыть рисунок в уроке";gallery.Children.Add(b);
        }
        if(gallery.Children.Count>0)page.Children.Add(Gap(gallery));
        void Section(string title,string empty,System.Collections.Generic.IEnumerable<(string,string,Action,Action)> rows){
            var box=new StackPanel();box.Children.Add(Gap(Txt(title,20,true)));int count=0;
            foreach(var (label,meaning,open,remove) in rows){count++;var row=new DockPanel{Margin=new Thickness(0,4,0,4)};
                var del=Btn("×",remove,"Background");del.ToolTip="Удалить";DockPanel.SetDock(del,Dock.Right);row.Children.Add(del);
                var trans=Txt(meaning,13,false,"Muted");trans.MaxWidth=210;trans.Margin=new Thickness(7,0,8,0);DockPanel.SetDock(trans,Dock.Right);row.Children.Add(trans);
                if(open!=null){var b=Btn(Txt(label),open,"Paper");b.HorizontalContentAlignment=HorizontalAlignment.Left;b.Padding=new Thickness(0,6,4,6);row.Children.Add(b);}else row.Children.Add(Txt(label,15,true));
                box.Children.Add(Rule(row,false));
            }
            if(count==0)box.Children.Add(Txt(empty,14,false,"Muted"));page.Children.Add(Gap(Card(box)));
        }
        Section("My words","Включи лупу, выбери слово в Learn и нажми «В блокнот».",P.Words.Select(k=>((string,string,Action,Action))(k.Key,k.Value,null,()=>{P.Words.Remove(k.Key);Save();Navigate("Notebook");})));
        Section("My sentences","Здесь появятся предложения после завершения урока.",entries.Select(s=>((string,string,Action,Action))(s.En,string.IsNullOrWhiteSpace(P.Reviews[s.Id].Translation)?s.Ru:P.Reviews[s.Id].Translation,()=>Reopen(s),()=>{P.Reviews.Remove(s.Id);if(lesson?.Id==s.Id)SelectLesson(store.Next());Save();Navigate("Notebook");})));
    }
    void Reopen(Sentence s){
        page.Children.Clear();page.Children.Add(Gap(Card(Txt(s.En,24,true),"Lavender")));
        var review=P.Reviews[s.Id];page.Children.Add(Gap(Card(Txt(review.Translation))));
        page.Children.Add(Gap(Card(Txt(s.Ru),"Sage")));
        if(!string.IsNullOrEmpty(review.Drawing))page.Children.Add(new InkCanvas{Height=177,Strokes=Decode(review.Drawing),EditingMode=InkCanvasEditingMode.None});
        page.Children.Add(Btn("В блокнот",()=>Navigate("Notebook")));
    }
}