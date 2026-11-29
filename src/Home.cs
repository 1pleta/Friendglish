using System;
using System.Linq;
using System.Collections.Generic;
using System.Windows;
using System.Windows.Controls;
using System.Windows.Controls.Primitives;

namespace Friendglish;
public partial class Shell {
    string Themed(string cozy,string garage,string terminal)=>P.Theme switch{"Garage"=>garage,"Terminal"=>terminal,_=>cozy};
    string Motivation(){
        var today=DateTime.Today;var sessions=P.Sessions.Values.OrderBy(x=>x.Start).ToList();
        var previous=sessions.Where(x=>x.Day<today).LastOrDefault();
        var recent=sessions.Where(x=>x.Day>=today.AddDays(-7)&&x.Day<today).ToList();
        var earlier=sessions.Where(x=>x.Day>=today.AddDays(-14)&&x.Day<today.AddDays(-7)).ToList();
        bool completePeriods=P.TrackingSince!=default&&P.TrackingSince.Date<today.AddDays(-14);
        var r=recent.Where(x=>x.Hints.HasValue).ToArray();var e=earlier.Where(x=>x.Hints.HasValue).ToArray();
        bool improvement=completePeriods&&r.Length>=3&&e.Length>=3&&r.Concat(e).Select(x=>x.Count).Distinct().Count()==1&&r.Average(x=>x.Hints.Value)<e.Average(x=>x.Hints.Value);
        bool Once(string id)=>!P.Shown.TryGetValue(id,out var date)||date==today;
        var events=store.Motivation.GetProperty("events").EnumerateArray().ToDictionary(el=>el.GetProperty("id").GetString());
        foreach(var item in store.Motivation.GetProperty("selection").GetProperty("priority").EnumerateArray()){
            var id=item.GetString();bool match=id switch{
                "story_complete"=>store.Complete&&Once(id),
                "comeback"=>sessions.Any(x=>x.Day==today)&&previous!=null&&(today-previous.Day).Days>=3,
                "half_story"=>P.Position*2>=store.Story.Sentences.Length&&Once(id),
                "first_lesson"=>sessions.Count==1&&sessions[0].Day==today&&Once(id),
                "bonus_lesson"=>sessions.Any(x=>x.Bonus&&x.Day==today),
                "fewer_hints"=>improvement,
                "weekly_growth"=>completePeriods&&recent.Sum(x=>x.Count)>earlier.Sum(x=>x.Count),
                "sentences_10"=>P.Position>=10&&Once(id),"welcome"=>P.Position==0,"general"=>true,_=>false};
            if(!match)continue;
            if(!P.Shown.TryGetValue(id,out var shown)||shown!=today){P.Shown[id]=today;Save();}
            var phrases=events[id].GetProperty("messages").GetProperty(P.Theme);
            int index=(today.DayOfYear+today.Year+id.Length)%phrases.GetArrayLength();
            return phrases[index].GetString().Replace("{sentences}",P.Position.ToString());
        }
        return "";
    }
    void Home(){
        var hero=new DockPanel();var art=Art("Puffy.xaml",119);art.Width=195;DockPanel.SetDock(art,Dock.Right);hero.Children.Add(art);
        var intro=new StackPanel{VerticalAlignment=VerticalAlignment.Center};intro.Children.Add(Txt(greeting,30,true));intro.Children.Add(Txt(Themed("Продолжим нашу историю? ♡","Маршрут продолжается.","LOCAL MODE · READY"),15,false,"Muted"));hero.Children.Add(intro);
        page.Children.Add(Gap(Card(hero,"Lavender")));
        UniformGrid Band(int columns){var band=new UniformGrid{Columns=columns};page.Children.Add(Gap(band));return band;}
        void Tile(UniformGrid band,UIElement body){var tile=Card(body,"Paper",12);tile.Margin=new Thickness(2);band.Children.Add(tile);}
        var top=Band(2);var timerBox=new StackPanel();timerBox.Children.Add(Txt(Themed("Следующий урок","Следующий пит-стоп","NEXT TASK"),14));remaining=Txt("",24,true);timerBox.Children.Add(remaining);Tile(top,timerBox);UpdateClock();
        var progress=new StackPanel();progress.Children.Add(Txt("Прогресс истории"));progress.Children.Add(Txt(P.Position+" / "+store.Story.Sentences.Length,17,true));
        progress.Children.Add(Gap(new ProgressBar{Maximum=store.Story.Sentences.Length,Value=P.Position,Height=5,Background=Brush("Lavender"),Foreground=Brush("Accent")},5));
        progress.Children.Add(Btn(store.Complete?"Финал":"Продолжить историю",()=>Navigate("Learn")));Tile(top,progress);
        page.Children.Add(Gap(Txt(Themed("Твой маленький прогресс","Telemetry","SESSION LOG"),20,true),5));
        var metrics=Band(4);var sessions=P.Sessions.Values;
        foreach(var (label,count) in new[]{("Предложений",P.Position),("Слов в блокноте",P.Words.Keys.Distinct(StringComparer.OrdinalIgnoreCase).Count()),("Дней с английским",sessions.Select(x=>x.Day).Distinct().Count()),("Рисунков",P.Reviews.Values.Count(x=>!string.IsNullOrWhiteSpace(x.Drawing)))}){
            var metric=new StackPanel();metric.Children.Add(Txt(count.ToString(),24,true));metric.Children.Add(Txt(label,12,false,"Muted"));Tile(metrics,metric);
        }
        var bottom=Band(2);var chart=new StackPanel();chart.Children.Add(Txt("Активность за неделю",17,true));var bars=new UniformGrid{Columns=7};
        var dates=Enumerable.Range(0,7).Select(i=>DateTime.Today.AddDays(i-6)).ToArray();
        int Count(DateTime day)=>sessions.Where(x=>x.Day==day).Sum(x=>x.Count);
        int max=Math.Max(1,dates.Max(Count));
        foreach(var day in dates){int count=Count(day);bool known=day>=P.TrackingSince.Date;
            var bar=new StackPanel{VerticalAlignment=VerticalAlignment.Bottom,HorizontalAlignment=HorizontalAlignment.Center,ToolTip=day.ToShortDateString()};
            bar.Children.Add(Txt(count>0||known?count.ToString():"—",12));
            bar.Children.Add(new Border{Background=Brush("Accent"),Height=count*43.0/max,Width=12});
            bar.Children.Add(Txt(day.ToString("dd.MM"),10,false,"Muted"));bars.Children.Add(bar);
        }
        chart.Children.Add(bars);if(dates[0]<P.TrackingSince.Date)chart.Children.Add(Txt("До обновления данные неполные",11,false,"Muted"));Tile(bottom,chart);
        var note=new StackPanel();note.Children.Add(Gap(Txt(Themed("Пушистик заметил… ♡","Дорожный журнал","SYSTEM MESSAGE"),17,true),6));note.Children.Add(Txt(Motivation()));Tile(bottom,note);
        var tip=new StackPanel();tip.Children.Add(Txt("Совет дня",16,true));tip.Children.Add(Txt(store.Tips[(DateTime.Today.DayOfYear-1)%store.Tips.Length]));page.Children.Add(Card(tip));
    }
}
