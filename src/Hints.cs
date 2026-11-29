using System;
using System.Linq;
using System.Text.RegularExpressions;
using System.Windows;
using System.Windows.Controls;
using System.Windows.Controls.Primitives;
using System.Windows.Documents;
using System.Windows.Input;
using System.Windows.Threading;

namespace Friendglish;
public partial class Shell {
    bool magnifying;
    Button magnifier;
    void SetMagnifier(bool enabled){
        magnifying=enabled;
        if(magnifier!=null){
            magnifier.Content=enabled?"⌕  Лупа включена":"⌕  Лупа";
            magnifier.Background=Brush(enabled?"Accent":"Lavender");
            magnifier.Foreground=Brush(enabled&&P.Theme!="Cozy"?"#101810":"Ink");
        }
    }
    Popup wordPopup;
    readonly DispatcherTimer closeDelay=new(){Interval=TimeSpan.FromMilliseconds(400)};
    void CloseWord(){closeDelay.Stop();if(wordPopup!=null)wordPopup.IsOpen=false;wordPopup=null;}
    void DelayClose(){closeDelay.Stop();closeDelay.Start();}
    void Word(Run anchor,string term){
        if(!magnifying||lesson==null)return;
        CloseWord();
        var box=new StackPanel();box.Children.Add(Txt(term,17,true));
        var key=store.DictionaryKey(term);bool allowed=store.Reveal(lesson,key);var meaning=allowed?store.Dictionary[key]:null;RefreshHints();box.Children.Add(Gap(Txt(meaning??(key==null?"Перевод не найден":"Подсказки закончились"),14),5));
        if(meaning!=null){
            SetMagnifier(false);
            var b=Btn(P.Words.ContainsKey(key)?"Уже в блокноте":"В блокнот",()=>{P.Words[key]=meaning;Save();CloseWord();},"Sage");box.Children.Add(b);
        }
        ShowWordPopup(anchor,box);
    }
    void ShowLens(Run anchor,string token){
        if(!magnifying)return;
        var button=Btn("⌕",()=>Word(anchor,token));
        button.Padding=new Thickness(4,1,4,1);button.ToolTip="Показать перевод слова";
        ShowWordPopup(anchor,button);
    }
    void ShowWordPopup(Run anchor,UIElement content){
        CloseWord();closeDelay.Tick-=CloseAfterHover;closeDelay.Tick+=CloseAfterHover;
        var border=Card(content,"Paper",content is Button?2:10);border.BorderBrush=Brush("Accent");border.BorderThickness=new Thickness(1);
        border.MouseEnter+=(_,__)=>closeDelay.Stop();border.MouseLeave+=(_,__)=>DelayClose();
        var point=anchor.ContentStart.GetCharacterRect(LogicalDirection.Forward);
        wordPopup=new Popup{Child=border,AllowsTransparency=true,PlacementTarget=(UIElement)anchor.Parent,
            Placement=PlacementMode.Relative,HorizontalOffset=point.Left,VerticalOffset=point.Bottom,StaysOpen=true};
        wordPopup.IsOpen=true;
    }
    void CloseAfterHover(object sender,EventArgs e)=>CloseWord();
    TextBlock hintCounter;
    void RefreshHints(){hintCounter.Text="Осталось подсказок: "+(2-store.Keys(lesson).Count)+" из 2";}
    void AddWords(TextBlock text){
        foreach(Match m in Regex.Matches(lesson.En,@"[A-Za-z]+(?:['’][A-Za-z]+)*|[^A-Za-z]+")){
            var token=m.Value;var run=new Run(token);text.Inlines.Add(run);
            if(!char.IsAsciiLetter(token[0]))continue;
            run.MouseEnter+=(_,__)=>{run.Cursor=magnifying?Cursors.Hand:Cursors.Arrow;if(magnifying){run.TextDecorations=TextDecorations.Underline;ShowLens(run,token);}};
            run.MouseLeave+=(_,__)=>{run.TextDecorations=null;DelayClose();};run.MouseLeftButtonDown+=(_,__)=>Word(run,token);
        }
    }
}
