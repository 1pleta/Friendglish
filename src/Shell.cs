using System;
using System.Collections.Generic;
using System.Diagnostics;
using System.IO;
using System.Linq;
using System.Windows;
using System.Windows.Controls;
using System.Windows.Controls.Primitives;
using System.Windows.Input;
using System.Windows.Markup;
using System.Windows.Media;
using System.Windows.Media.Imaging;
using System.Windows.Shell;
using System.Windows.Threading;
using Forms=System.Windows.Forms;
using Path=System.IO.Path;
using Shape=System.Windows.Shapes.Path;

namespace Friendglish;
public partial class Shell : Window {
    readonly Store store;
    Profile P=>store.P;
    readonly Grid layout=new(), workspace=new();
    readonly StackPanel page=new(), nav=new();
    readonly ScrollViewer scroll=new(){VerticalScrollBarVisibility=ScrollBarVisibility.Auto,HorizontalScrollBarVisibility=ScrollBarVisibility.Disabled};
    readonly Dictionary<string,Button> links=new();
    string screen="Home";
    readonly TextBlock footer=new();
    TextBlock remaining;

    Forms.NotifyIcon tray;
    Forms.ToolStripMenuItem pause;
    System.Drawing.Icon trayIcon;
    Window reminder;
    bool exiting;
    readonly DispatcherTimer timer=new(){Interval=TimeSpan.FromSeconds(3)};
    readonly Stopwatch elapsed=Stopwatch.StartNew();
    double unsavedTime;
    public Shell(Store data,bool initializeStartup=true) {
        store=data;
        using(var s=File.OpenRead(AssetPath("Theme.xaml")))Resources.MergedDictionaries.Add((ResourceDictionary)XamlReader.Load(s));
        ApplyTheme();Title="Friendglish"; Width=920;Height=820;MinWidth=635;MinHeight=480;
        Width=Math.Min(Width,SystemParameters.WorkArea.Width);Height=Math.Min(Height,SystemParameters.WorkArea.Height);
        FontSize=(double)Resources["BodySize"];
        
        WindowStartupLocation=WindowStartupLocation.CenterScreen;WindowStyle=WindowStyle.None;
        WindowChrome.SetWindowChrome(this,new WindowChrome{CaptionHeight=59,ResizeBorderThickness=new Thickness(5),GlassFrameThickness=new Thickness(0),CornerRadius=new CornerRadius(10),UseAeroCaptionButtons=false});
        Icon=BitmapFrame.Create(new Uri(AssetPath("Friendglish.ico")));
        Content=layout;layout.Margin=new Thickness(18,0,18,0);
        layout.RowDefinitions.Add(new RowDefinition{Height=new GridLength(64)});
        layout.RowDefinitions.Add(new RowDefinition());
        layout.RowDefinitions.Add(new RowDefinition{Height=new GridLength(39)});
        var header=new DockPanel {LastChildFill=true};
        var chrome=Row();WindowChrome.SetIsHitTestVisibleInChrome(chrome,true);DockPanel.SetDock(chrome,Dock.Right);header.Children.Add(chrome);
        chrome.Children.Add(Chrome("−","Свернуть",()=>WindowState=WindowState.Minimized));
        chrome.Children.Add(Chrome("□","Размер окна",ToggleSize));chrome.Children.Add(Chrome("×","Скрыть в трей",Close));
        var brand=Row();brand.Children.Add(IconView("Cloud",26));brand.Children.Add(Txt("Friendglish",25,true));
        header.Children.Add(brand);
        layout.Children.Add(Rule(header,false));Grid.SetRow(workspace,1);layout.Children.Add(workspace);
        workspace.ColumnDefinitions.Add(new ColumnDefinition{Width=new GridLength(122)});
        workspace.ColumnDefinitions.Add(new ColumnDefinition());
        var side=new DockPanel{Margin=new Thickness(0,16,12,14)};
        var motto=Txt("Your little\nEnglish friend.",13,false,"Muted");motto.Margin=new Thickness(10,18,0,15);DockPanel.SetDock(motto,Dock.Bottom);side.Children.Add(motto);
        side.Children.Add(nav);workspace.Children.Add(side);
        foreach(var name in new[]{"Home","Learn","Notebook","Settings"}){
            var row=Row();row.Children.Add(IconView(name,17));row.Children.Add(Txt(name,15));
            var b=Btn(row,()=>Navigate(name),"Background");b.HorizontalContentAlignment=HorizontalAlignment.Left;b.Margin=new Thickness(0,1,0,7);
            b.Padding=new Thickness(9,10,7,10);links[name]=b;nav.Children.Add(b);
        }
        scroll.Content=page;scroll.Margin=new Thickness(0,16,0,12);page.Margin=new Thickness(1,0,4,0);
        Grid.SetColumn(scroll,1);workspace.Children.Add(scroll);
        var foot=new DockPanel();var love=Txt("Your little English friend.",12,false,"Muted");DockPanel.SetDock(love,Dock.Right);foot.Children.Add(love);
        var dot=new System.Windows.Shapes.Ellipse{Fill=Brush("#9BB6A4"),Width=7,Height=7,Margin=new Thickness(0,0,7,0)};DockPanel.SetDock(dot,Dock.Left);foot.Children.Add(dot);
        footer.VerticalAlignment=VerticalAlignment.Center;footer.FontSize=12;footer.SetResourceReference(TextBlock.ForegroundProperty,"Muted");foot.Children.Add(footer);
        var footline=Rule(foot,true);Grid.SetRow(footline,2);layout.Children.Add(footline);
        footer.Text=string.IsNullOrWhiteSpace(store.Notice)?"Friendglish · v0.2.2":store.Notice;
        if(initializeStartup && store.CanSave){
            try{
                if(P.AutoStart!=false){Desktop.Startup(true);P.AutoStart=true;Save();}
            }catch(Exception){footer.Text="Windows не удалось настроить автозапуск.";}
        }
        draftTimer.Tick+=(_,__)=>FlushDraft();
        PreviewKeyDown+=(_,e)=>{if(e.Key==Key.Escape && (magnifying||wordPopup!=null)){SetMagnifier(false);CloseWord();e.Handled=true;}};
        BuildTray();Navigate("Home");timer.Tick+=(_,__)=>Tick();timer.Start();
        Closing+=(_,e)=>{FlushDraft();SetMagnifier(false);CloseWord();if(!exiting){e.Cancel=true;Hide();Save();}};
        Closed+=(_,__)=>{timer.Stop();tray.Visible=false;tray.Dispose();trayIcon.Dispose();reminder?.Close();Save();};
    }
    string greeting;
    void ApplyTheme(){
        if(P.Theme is not ("Garage" or "Terminal"))P.Theme="Cozy";
        var dir=Path.Combine(AppContext.BaseDirectory,"themes");
        using var f=File.OpenRead(Path.Combine(dir,P.Theme+".xaml"));
        var colors=(ResourceDictionary)XamlReader.Load(f);
        var theme=System.Text.Json.JsonSerializer.Deserialize<Dictionary<string,System.Text.Json.JsonElement>>(File.ReadAllText(Path.Combine(dir,P.Theme+".json")));
        greeting=theme["Greeting"].GetString();
        var original=Resources.MergedDictionaries[0];
        foreach(var pair in new[]{("Background","BackgroundBrush"),("Paper","CardBrush"),("Lavender","HeroBrush"),("Ink","TextBrush"),("Accent","AccentBrush"),("Muted","MutedBrush"),("Round","CardRadius"),("Typeface","ThemeFont")})
            Resources[pair.Item1]=colors[pair.Item2];
        foreach(var key in new[]{"Sage","Pink","Cream","Line"})Resources[key]=P.Theme=="Cozy"?original[key]:colors[key=="Line"?"HeroBrush":"CardBrush"];
        SetResourceReference(BackgroundProperty,"Background");SetResourceReference(ForegroundProperty,"Ink");SetResourceReference(FontFamilyProperty,"Typeface");
        foreach(var link in links.Values)link.SetResourceReference(ForegroundProperty,"Ink");
        footer.SetResourceReference(TextBlock.ForegroundProperty,"Muted");
    }
    static string AssetPath(string name)=>Path.Combine(AppContext.BaseDirectory,"assets",name);
    FrameworkElement Art(string name,double height){
        if(name=="Puffy.xaml"&&P.Theme=="Garage"){
            var path=AssetPath("Garage.png");
            if(File.Exists(path))return new Image{Source=BitmapFrame.Create(new Uri(path)),Stretch=Stretch.Uniform,Height=height};
            return Txt("GARAGE",24,true);
        }
        using var stream=File.OpenRead(AssetPath(name=="Puffy.xaml"&&P.Theme!="Cozy"?P.Theme+".xaml":name));var art=(FrameworkElement)XamlReader.Load(stream);art.Height=height;return art;
    }
    Brush Brush(string name)=>TryFindResource(name) as Brush ?? (Brush)new BrushConverter().ConvertFromString(name);
    TextBlock Txt(string text,double size=14,bool bold=false,string color="Ink"){var t=new TextBlock{Text=text,FontSize=size,FontWeight=bold?FontWeights.SemiBold:FontWeights.Normal,Foreground=Brush(color),VerticalAlignment=VerticalAlignment.Center,TextWrapping=TextWrapping.Wrap};t.SetResourceReference(TextBlock.ForegroundProperty,color);return t;}
    StackPanel Row()=>new(){Orientation=Orientation.Horizontal,VerticalAlignment=VerticalAlignment.Center};
    static T Gap<T>(T element,double bottom=10) where T:FrameworkElement {element.Margin=new Thickness(0,0,0,bottom);return element;}
    Border Card(UIElement child,string color="Paper",double inset=18)=>new(){Child=child,Background=Brush(color),CornerRadius=(CornerRadius)Resources["Round"],Padding=inset==18?(Thickness)Resources["Inset"]:new Thickness(inset)};
    Border Rule(UIElement child,bool top)=>new(){Child=child,BorderBrush=Brush("Line"),BorderThickness=top?new Thickness(0,1,0,0):new Thickness(0,0,0,1)};
    Button Btn(object content,Action action,string color="Lavender"){
        var b=new Button{Content=content,Background=Brush(color)};if(color=="Accent"&&P.Theme!="Cozy")b.Foreground=Brush("#101810");if(TryFindResource(color)!=null)b.SetResourceReference(Button.BackgroundProperty,color);b.Click+=(_,__)=>action();return b;
    }
    Button Chrome(string glyph,string hint,Action action){var b=Btn(glyph,action,"Background");b.ToolTip=hint;b.Padding=new Thickness(7,2,7,3);b.FontSize=17;return b;}
    void ToggleSize()=>WindowState=WindowState==WindowState.Maximized?WindowState.Normal:WindowState.Maximized;
    FrameworkElement IconView(string key,double size) {
        string geometry=key switch {
          "Home"=>"M2,10 L12,2 22,10 M5,9 V22 H10 V15 H15 V22 H19 V9",
          "Learn"=>"M3,17 L3,22 8,21 21,8 Q23,6 21,4 L19,2 Q18,1 16,3 Z M14,5 L19,10",
          "Read"=>"M12,5 Q7,2 2,3 V19 Q7,18 12,22 Q17,18 22,19 V3 Q17,2 12,5 V22",
          "Chat"=>"M5,17 L3,22 9,20 C23,24 27,7 16,3 C5,-1 -2,10 5,17Z",
          "Notebook"=>"M5,2 H21 V22 H5 Z M8,19 H18 M13,14 C4,8 10,4 13,8 C17,3 21,9 13,14Z",
          "Settings"=>"M9,3 L10,1 14,1 15,4 18,5 21,5 23,9 21,12 22,15 23,17 20,20 17,19 14,21 13,23 9,22 8,19 5,18 3,19 1,15 3,12 2,9 1,7 4,4 7,5Z M16,12 A4,4 0 1 1 8,12 A4,4 0 1 1 16,12",
          "Clock"=>"M22,12 A10,10 0 1 1 2,12 A10,10 0 1 1 22,12 M12,5 V12 L8,15",
          "Tip"=>"M8,16 C0,8 7,1 12,2 C19,2 22,10 16,16 L15,19 H9Z M10,22 H14",
          _=>"M5,19 C-1,18 0,10 5,9 C6,2 15,2 17,8 C24,7 26,18 20,19Z"};
        var icon=new Shape{Data=Geometry.Parse(geometry),Stroke=Brush("Muted"),StrokeThickness=1.45,StrokeLineJoin=PenLineJoin.Round,Stretch=Stretch.Uniform,Width=size,Height=size,VerticalAlignment=VerticalAlignment.Center,Margin=new Thickness(0,0,7,0)};icon.SetResourceReference(Shape.StrokeProperty,"Muted");return icon;
    }
    void Save(){if(!store.Save())footer.Text=store.Notice;}
    public void Open(){Show();if(WindowState==WindowState.Minimized)WindowState=WindowState.Normal;Activate();}
    public void Navigate(string name) {
        if(screen=="Learn")FlushDraft();
        SetMagnifier(false);
        if(!links.ContainsKey(name))return;
        if(name=="Learn")reminder?.Close();
        CloseWord();screen=name;page.Children.Clear();scroll.ScrollToTop();remaining=null;
        foreach(var kv in links)kv.Value.Background=Brush(kv.Key==name?"Lavender":"Background");
        switch(name){case "Home": Home();break;case "Learn":Learn();break;case "Notebook":Notebook();break;case "Settings":Settings();break;}
    }
    void BuildTray() {
        var menu=new Forms.ContextMenuStrip();menu.Items.Add("Открыть Friendglish",null,(_,__)=>Open());
        menu.Items.Add("Начать мини-урок",null,(_,__)=>StartLesson());
        pause=new Forms.ToolStripMenuItem("Приостановить уведомления"){Checked=P.Paused};pause.Click+=(_,__)=>{P.Paused=!P.Paused;pause.Checked=P.Paused;reminder?.Close();UpdateClock();Save();};menu.Items.Add(pause);
        menu.Items.Add("Полностью выйти",null,(_,__)=>ExitApp());
        trayIcon=new System.Drawing.Icon(AssetPath("Friendglish.ico"));tray=new Forms.NotifyIcon{Icon=trayIcon,Text="Friendglish",Visible=true,ContextMenuStrip=menu};tray.DoubleClick+=(_,__)=>Open();
    }
    public void ExitApp(){exiting=true;Close();Application.Current.Shutdown();}
    void UpdateClock(){
        if(remaining==null)return;
        remaining.Text=store.Complete?"История завершена":!P.Background?"Выключен":P.Paused?"Пауза":Themed(Math.Ceiling(P.Seconds/60)+" мин",Math.Ceiling(P.Seconds/60)+" км",TimeSpan.FromSeconds(Math.Ceiling(P.Seconds)).ToString(@"hh\:mm\:ss"));
    }
    void Tick(){
        var delta=elapsed.Elapsed.TotalSeconds;elapsed.Restart();
        if((IsVisible&&WindowState!=WindowState.Minimized&&screen=="Learn"&&lesson!=null)||store.Complete||delta>9||!P.Background||P.Paused||reminder!=null||!Desktop.Active())return;
        P.Seconds=Math.Max(0,P.Seconds-delta);unsavedTime+=delta;UpdateClock();
        if(unsavedTime>=60){Save();unsavedTime=0;}
        if(P.Seconds<=0 && !(P.Quiet&&Desktop.Fullscreen()))ShowReminder();
    }
    void StartLesson(){reminder?.Close();Open();Navigate("Learn");}
    void ShowReminder(){
        if(reminder!=null||store.Complete||(IsVisible&&WindowState!=WindowState.Minimized&&screen=="Learn"&&lesson!=null))return;
        var pop=new Window{Title="Friendglish · Мини-урок",WindowStyle=WindowStyle.None,ResizeMode=ResizeMode.NoResize,ShowActivated=false,ShowInTaskbar=false,Topmost=true,Width=325,SizeToContent=SizeToContent.Height,Background=Brush("Background"),Foreground=Brush("Ink"),FontFamily=FontFamily,Resources=Resources};
        var box=new StackPanel();box.Children.Add(Txt(Themed("Puffy ♡","Пит-стоп","NEXT TASK"),15,true));
        if(P.Theme=="Garage"){
            var car=Art("Puffy.xaml",54);box.Children.Add(car);
            if(SystemParameters.ClientAreaAnimation){
                var transform=new TranslateTransform();car.RenderTransform=transform;
                car.Loaded+=(_,__)=>transform.BeginAnimation(TranslateTransform.XProperty,new System.Windows.Media.Animation.DoubleAnimation(80,0,TimeSpan.FromMilliseconds(330)));
            }
        }box.Children.Add(Gap(Txt("Время для маленького урока",20,true),10));
        var s=store.Next();box.Children.Add(Gap(Txt(s.En,16),12));var actions=Row();
        actions.Children.Add(Btn("Начать",StartLesson));actions.Children.Add(Btn("+10 мин",()=>ResetReminder(10),"Paper"));actions.Children.Add(Btn("Пропустить",()=>ResetReminder(P.Interval),"Paper"));box.Children.Add(actions);
        pop.Content=Card(box,"Lavender",15);pop.SourceInitialized+=(_,__)=>Desktop.NoActivate(pop);
        pop.Loaded+=(_,__)=>{pop.Left=SystemParameters.WorkArea.Right-pop.ActualWidth-18;pop.Top=SystemParameters.WorkArea.Bottom-pop.ActualHeight-18;};
        pop.Closed+=(_,__)=>reminder=null;reminder=pop;pop.Show();
    }
    void ResetReminder(int minutes){P.Seconds=minutes*60;reminder?.Close();UpdateClock();Save();}
}