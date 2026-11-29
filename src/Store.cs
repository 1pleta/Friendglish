using System;
using System.Collections.Generic;
using System.IO;
using System.Linq;
using System.Security.Cryptography;
using System.Text;
using System.Text.Json;

namespace Friendglish;

public record Sentence(string Id, string Level, string En, string Ru);
public record Line(int Id,string En,string Ru);
public record Story(string Id,string Level,string CompletionText,Line[] Sentences);
public class Review {
    public Sentence Block { get; set; }
    public string Translation { get; set; } = "";
    public int Stage { get; set; }
    public DateTime Due { get; set; }
    public DateTime Last { get; set; }
    public string Drawing { get; set; } = "";
}
public record LessonDraft(string Key,string Text,string Ink);
public class Profile {
    public LessonDraft Draft {get;set;}
    public int Position {get;set;}
    public DateTime FirstLesson {get;set;}
    public string Theme {get;set;}="Cozy";
    public int Interval { get; set; } = 60;
    public string Level { get; set; } = "A2";
    public List<string> Interests { get; set; } = new() {"Музыка", "Видеоигры", "Технологии"};
    public bool Background { get; set; } = true;
    public bool Quiet { get; set; } = true;
    public bool Paused { get; set; }
    public double Seconds { get; set; } = 3600;
    public Dictionary<string,Review> Reviews { get; set; } = new();
    public Dictionary<string,string> Words { get; set; } = new();
    public int Version {get;set;}
    public bool? AutoStart {get;set;}
    public DateTime TrackingSince {get;set;}
    public Dictionary<string,Session> Sessions {get;set;}=new();
    public Dictionary<string,HashSet<string>> Hints {get;set;}=new();
    public Dictionary<string,DateTime> Shown {get;set;}=new();
    public int PendingSize {get;set;}
    public bool Bonus {get;set;}
}
public record Session(DateTime Day,int Start,int Count,int? Hints,bool Bonus);
public class Store {
    public static readonly string[] Levels = {"A1","A2","B1","B2"};
    public static readonly int[] Intervals = {15,30,60,120};
    public static readonly JsonSerializerOptions Json = new() {PropertyNameCaseInsensitive=true, WriteIndented=true};
    public readonly Story Story = Content<Story>("story");
    public bool Complete => P.Position>=Story.Sentences.Length;
    public Sentence[] Sentences => P.Reviews.Values.Select(r=>r.Block).Where(s=>s!=null).ToArray();
    public readonly Dictionary<string,string> Dictionary = Content<Dictionary<string,string>>("dictionary");
    public readonly string[] Tips = Content<string[]>("tips");
    public Profile P { get; private set; } = new();
    readonly string folder;
    bool protectedProfile;
    public bool CanSave => !protectedProfile;
    public readonly JsonElement Motivation=Content<JsonElement>("motivation");
    public string Notice { get; private set; } = "";
    static T Content<T>(string name) => JsonSerializer.Deserialize<T>(File.ReadAllText(Path.Combine(AppContext.BaseDirectory,"content",name+".json")),Json);
    public Store(string directory = null) {
        folder = directory ?? Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData),"Friendglish");
        foreach(var name in new[]{"profile.json","profile.bak"}) {
            string path=Path.Combine(folder,name);
            if (!File.Exists(path)) continue;
            try {
                using var input=File.OpenRead(path);var p=JsonSerializer.Deserialize<Profile>(input,Json);
                if (p==null) throw new InvalidDataException();
                p.Reviews ??= new(); p.Words ??= new(); p.Interests ??= new();
                p.Reviews=p.Reviews.Where(k=>k.Value!=null).ToDictionary(k=>k.Key,k=>k.Value);
                if (!Intervals.Contains(p.Interval)) p.Interval=60;
                if (!Levels.Contains(p.Level)) p.Level="A2";
                p.Seconds=Math.Clamp(p.Seconds,0,p.Interval*60);
                if(p.Position<0||p.Position>Story.Sentences.Length)throw new InvalidDataException();
                if(p.Version<2 && name=="profile.json"){
                    var backup=Path.Combine(folder,"profile.pre-v02.json");
                    if(!File.Exists(backup))File.Copy(path,backup);
                }
                P=p; break;
            } catch(Exception e) when(e is IOException or JsonException or UnauthorizedAccessException or InvalidDataException) {
                protectedProfile=true;Notice="Профиль повреждён или недоступен. Сохранение отключено.";
            }
        }
        if(P.Version<2){
            P.TrackingSince=DateTime.Today;
            foreach(var r in P.Reviews.Values){
                if(r.Block==null||r.Last==default)continue;
                var parts=r.Block.Id.Split('-');
                if(parts.Length==2 && int.TryParse(parts[0],out int first) && int.TryParse(parts[1],out int last) && first>=1&&last>=first&&last<=P.Position)
                    P.Sessions[r.Block.Id]=new Session(r.Last.ToLocalTime().Date,first,last-first+1,null,false);
            }
            P.Version=2; Save();
        }
    }
    public bool Save() {
        try {
            if(protectedProfile)return false;
            Directory.CreateDirectory(folder);
            var target=Path.Combine(folder,"profile.json");
            string temp=target+".tmp";
            using(var f=new FileStream(temp,FileMode.Create,FileAccess.Write,FileShare.None)) {
                JsonSerializer.Serialize(f,P,Json); f.Flush(true);
            }
            if(File.Exists(target)) File.Replace(temp,target,Path.Combine(folder,"profile.bak"),true);
            else File.Move(temp,target);
            return true;
        } catch(Exception e) when(e is IOException or UnauthorizedAccessException) {Notice="Не удалось сохранить изменения на диске.";return false;}
    }
    public Sentence Next(string previous=null) {
        if(Complete)return null;
        var day=P.FirstLesson==default?1:(DateTime.Today-P.FirstLesson.Date).Days+1;
        var lines=Story.Sentences.OrderBy(x=>x.Id).Skip(Math.Max(0,P.Position)).Take(P.PendingSize is >=1 and <=4?P.PendingSize:day<=14?2:day<=21?3:4).ToArray();
        return new Sentence(lines[0].Id+"-"+lines[^1].Id,Story.Level,string.Join(" ",lines.Select(l=>l.En)),string.Join(" ",lines.Select(l=>l.Ru)));
    }
    public string HintId(Sentence s)=>Story.Id+"/"+s.Id;
    public HashSet<string> Keys(Sentence s){
        var id=HintId(s);if(!P.Hints.TryGetValue(id,out var keys))P.Hints[id]=keys=new();
        return keys;
    }
    public bool Reveal(Sentence s,string key){
        if(key==null)return false;
        if(P.Reviews.ContainsKey(s.Id))return true;
        var keys=Keys(s);if(keys.Contains(key))return true;
        if(keys.Count>=2)return false;
        keys.Add(key);if(Save())return true;
        keys.Remove(key);return false;
    }
    public bool Finish(Sentence s,string translation,string drawing){
        if(Next()?.Id!=s.Id || P.Sessions.ContainsKey(s.Id))return false;
        var ids=s.Id.Split('-').Select(int.Parse).ToArray();int size=ids[1]-ids[0]+1;
        var old=(P.Position,P.Seconds,P.PendingSize,P.Bonus,P.Draft);
        P.Sessions[s.Id]=new Session(DateTime.Today,ids[0],size,Keys(s).Count,P.Bonus);
        P.Reviews[s.Id]=new Review{Block=s,Translation=translation,Drawing=drawing,Last=DateTime.UtcNow};
        P.Draft=null;P.Position+=size;P.PendingSize=0;P.Bonus=false;P.Seconds=P.Interval*60;
        if(Save())return true;
        (P.Position,P.Seconds,P.PendingSize,P.Bonus,P.Draft)=old;
        P.Sessions.Remove(s.Id);P.Reviews.Remove(s.Id);return false;
    }
    public string DictionaryKey(string word) {
        string key=word.Trim().ToLowerInvariant().Trim('.',',','!','?',':',';','"','“','”','\'','’');
        if(Dictionary.ContainsKey(key))return key;
        foreach(var ending in new[]{"ies","ing","ed","es","s"}) {
            if(!key.EndsWith(ending)||key.Length<=ending.Length+1) continue;
            var stem=key[..^ending.Length];
            foreach(var root in new[]{ending=="ies"?stem+"y":stem,stem+"e",stem.Length>1&&stem[^1]==stem[^2]?stem[..^1]:stem})
                if(Dictionary.ContainsKey(root))return root;
        }
        return null;
    }
}