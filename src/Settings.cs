using System;
using System.Collections.Generic;
using System.Linq;
using System.Threading;
using System.Threading.Tasks;
using System.Windows;
using System.Windows.Controls;
using System.Windows.Input;

namespace Friendglish;
public partial class Shell {
    void Settings(){
        page.Children.Add(Gap(Txt("Make yourself at home",29,true)));
        var box=new StackPanel();page.Children.Add(Card(box));
        void Label(string s){var h=Txt(s,15,true);h.Margin=new Thickness(0,9,0,5);box.Children.Add(h);}
        void Checks(string name,bool value,Action<bool> change){
            var c=new CheckBox{Content=name,IsChecked=value};
            c.Click+=(_,__)=>{try{change(c.IsChecked==true);Save();}catch(Exception){c.IsChecked=value;footer.Text="Windows не удалось применить эту настройку.";}};box.Children.Add(c);
        }
        void Choices(string[] options,string selected,Action<string> choose){
            var row=new WrapPanel();foreach(string option in options){var b=Btn(option,()=>{choose(option);Save();Navigate("Settings");},option==selected?"Accent":"Background");b.Margin=new Thickness(0,0,5,0);row.Children.Add(b);}box.Children.Add(row);
        }
        Label("Оформление");Choices(new[]{"Cozy","Garage","Terminal"},P.Theme,v=>{P.Theme=v;ApplyTheme();});
        Label("Интервал занятий");Choices(Store.Intervals.Select(i=>i+" мин").ToArray(),P.Interval+" мин",v=>{P.Interval=int.Parse(v.Split(' ')[0]);ResetReminder(P.Interval);});
        Label("Фоновые уроки");
        Checks("Показывать мини-уроки",P.Background,v=>{P.Background=v;if(!v)reminder?.Close();});
        Checks("Не беспокоить в полноэкранных приложениях",P.Quiet,v=>P.Quiet=v);
        Checks("Запускать вместе с Windows",Desktop.Startup(),v=>{Desktop.Startup(v);P.AutoStart=v;});
    }
}
