package org.hy.common.callflow.ifelse;

import java.util.Map;

import org.hy.common.Help;
import org.hy.common.PartitionMap;
import org.hy.common.StringHelp;
import org.hy.common.TablePartitionLink;
import org.hy.common.XJavaID;
import org.hy.common.callflow.CallFlow;
import org.hy.common.callflow.common.ValueHelp;
import org.hy.common.callflow.enums.Comparer;
import org.hy.common.callflow.enums.ExportType;
import org.hy.common.callflow.execute.ExecuteElement;
import org.hy.common.callflow.file.IToXml;
import org.hy.common.db.DBSQL;
import org.hy.common.xml.log.Logger;





/**
 * 条件项
 * 
 * 支持两种形式：
 *      if ( A == B ) 的形式
 *      if ( A )      的形式。即NULL值的判定，或逻辑值的判定
 *
 * @author      ZhengWei(HY)
 * @createDate  2025-02-12
 * @version     v1.0
 *              v2.0  2025-08-16  添加：按导出类型生成三种XML内容
 *              v3.0  2026-07-21  修正：逻辑类型A值为NULL，B值没有配置时，日志表达式显示逻辑错误。
 *              v4.0  2026-12-25  添加：处理与解释自定义的上下文内容（仅在判定条件结果为真时才执行）
 */
public class ConditionItem implements IfElse ,XJavaID
{
    private static final Logger $Logger = new Logger(ConditionItem.class);
    
    
    
    /** 主键标识 */
    protected String                        id;
    
    /** 全局惟一标识ID */
    protected String                        xid;
    
    /** 注释。可用于日志的输出等帮助性的信息 */
    protected String                        comment;
    
    /** 比较器 */
    protected Comparer                      comparer;
    
    /** 
     * 参数类型。参数为数值类型时生效 
     * 
     * 未直接使用Class<?>原因是： 允许类不存在，仅在要执行时存在即可。
     * 优点：提高可移植性。
     */
    protected String                        valueClass;
    
    /** 数值A、上下文变量A、XID标识A（支持xxx.yyy.www） */
    protected String                        valueXIDA;
    
    /** 数值A，已解释完成的占位符（性能有优化，仅内部使用） */
    protected PartitionMap<String ,Integer> valueXIDAPlaceholders;
    
    /** 数值B、上下文变量B、XID标识B（支持xxx.yyy.www） */
    protected String                        valueXIDB;
    
    /** 数值B，已解释完成的占位符（性能有优化，仅内部使用） */
    protected PartitionMap<String ,Integer> valueXIDBPlaceholders;
    
    /** 向上下文中赋值 */
    protected String                        context;
    
    /** 向上下文中赋值，已解释完成的占位符（性能有优化，仅内部使用） */
    protected PartitionMap<String ,Integer> contextPlaceholders;
    
    
    
    public ConditionItem()
    {
        this(Comparer.Equal ,null ,null ,null);
    }
    
    
    
    /**
     * 构造器（主要用于判定对象是否为NULL；或Boolean类型的真假）
     *
     * @author      ZhengWei(HY)
     * @createDate  2025-02-12
     * @version     v1.0
     *
     * @param i_ValueXIDA   数值A、上下文变量A、XID标识A（支持xxx.yyy.www）
     */
    public ConditionItem(String i_ValueXIDA)
    {
        this(Comparer.Equal ,null ,i_ValueXIDA ,null);
    }
    
    
    /**
     * 构造器（主要用于两个变量、XID标识时）
     *
     * @author      ZhengWei(HY)
     * @createDate  2025-02-12
     * @version     v1.0
     *
     * @param i_Comparer    比较器
     * @param i_ValueXIDA   数值A、上下文变量A、XID标识A（支持xxx.yyy.www）
     * @param i_ValueXIDB   数值B、上下文变量B、XID标识B（支持xxx.yyy.www）
     */
    public ConditionItem(Comparer i_Comparer ,String i_ValueXIDA ,String i_ValueXIDB)
    {
        this(i_Comparer ,null ,i_ValueXIDA ,i_ValueXIDB);
    }
    
    
    /**
     * 构造器（主要用于有数值类的）
     *
     * @author      ZhengWei(HY)
     * @createDate  2025-02-12
     * @version     v1.0
     *
     * @param i_Comparer    比较器
     * @param i_ValueClass  参数类型。参数为数值类型时生效
     * @param i_ValueXIDA   数值A、上下文变量A、XID标识A（支持xxx.yyy.www）
     * @param i_ValueXIDB   数值B、上下文变量B、XID标识B（支持xxx.yyy.www）
     */
    public ConditionItem(Comparer i_Comparer ,String i_ValueClass ,String i_ValueXIDA ,String i_ValueXIDB)
    {
        this.comparer   = i_Comparer;
        this.valueClass = i_ValueClass;
        this.valueXIDA  = i_ValueXIDA;
        this.valueXIDB  = i_ValueXIDB;
    }
    
    
    
    /**
     * 允许判定。即：真判定
     * 
     * @author      ZhengWei(HY)
     * @createDate  2025-02-12
     * @version     v1.0
     *
     * @param i_Context  上下文类型的变量信息
     * @return           出错异常时抛出异常
     *                   返回判定结果 <= -1 时，表示假。同时在Switch逻辑下，
     *                     -1值表示走【假】值分支的第一个分支
     *                     -2值表示走【假】值分支的第二个分支
     *                     -n值表示走【假】值分支的第N个分支
     *                   返回判定结果 >=  1 时，表示真。同时在Switch逻辑下，
     *                      1值表示走【真】值分支的第一个分支
     *                      2值表示走【真】值分支的第二个分支
     *                      n值表示走【真】值分支的第N个分支
     *                   在Switch逻辑下，返回结果n值大于分支数量时，均走最后一个分支。
     * @throws Exception 
     */
    public int allow(Map<String ,Object> i_Context) throws Exception
    {
        if ( this.comparer == null )
        {
            throw new NullPointerException("ConditionItem comparer [" + Help.NVL(this.xid) + ":" + Help.NVL(this.comment) + "] is null.");
        }
        if ( this.valueXIDA == null )
        {
            throw new NullPointerException("ConditionItem valueA [" + Help.NVL(this.xid) + ":" + Help.NVL(this.comment) + "] is null.");
        }
        
        // B可以为空，表示判定A是否为空，或判定A是否为Boolean类型的真假
        if ( this.valueXIDB == null )
        {
            Object v_ValueA = ValueHelp.getValueReplace(this.valueXIDA ,this.valueXIDAPlaceholders ,this.gatValueClass() ,null ,i_Context);
            
            if ( Comparer.Equal.equals(this.comparer) )
            {
                if ( v_ValueA == null )
                {
                    // 等于NULL
                    return 1;
                }
                else if ( Boolean.class.equals(v_ValueA.getClass()) )
                {
                    return ((Boolean) v_ValueA) ? 1 : -1;
                }
                /*
                else if ( String.class.equals(v_ValueA.getClass()) )
                {
                    return Help.isNull(v_ValueA.toString()) ? 1 : -1;
                }
                */
                else
                {
                    return -1;
                }
            }
            else if ( Comparer.EqualNot.equals(this.comparer) )
            {
                if ( v_ValueA == null )
                {
                    // 不等于NULL
                    return -1;
                }
                else if ( Boolean.class.equals(v_ValueA.getClass()) )
                {
                    return (!(Boolean) v_ValueA) ? 1 : -1;
                }
                /*
                else if ( String.class.equals(v_ValueA.getClass()) )
                {
                    return !Help.isNull(v_ValueA.toString()) ? 1 : -1;
                }
                */
                else
                {
                    return 1;
                }
            }
            else
            {
                return v_ValueA != null ? 1 : -1;
            }
        }
        else
        {
            Object v_ValueA = ValueHelp.getValueReplace(this.valueXIDA ,this.valueXIDAPlaceholders ,this.gatValueClass() ,null ,i_Context);
            Object v_ValueB = ValueHelp.getValueReplace(this.valueXIDB ,this.valueXIDBPlaceholders ,this.gatValueClass() ,null ,i_Context);
            
            return this.comparer.compare(v_ValueA ,v_ValueB) ? 1 : -1;
        }
    }
    
    
    
    /**
     * 拒绝判定。即：假判定
     * 
     * @author      ZhengWei(HY)
     * @createDate  2025-02-12
     * @version     v1.0
     *
     * @param i_Context  上下文类型的变量信息
     * @return           返回判定结果或抛出异常
     */
    public int reject(Map<String ,Object> i_Context) throws Exception
    {
        return allow(i_Context) * -1;
    }
    
    
    
    /**
     * 获取：向上下文中赋值
     */
    public synchronized String getContext()
    {
        return context;
    }

    
    
    /**
     * 设置：向上下文中赋值
     * 
     * @param i_Context 向上下文中赋值
     */
    public synchronized void setContext(String i_Context)
    {
        PartitionMap<String ,Integer> v_PlaceholdersOrg = null;
        if ( !Help.isNull(i_Context) )
        {
            v_PlaceholdersOrg = StringHelp.parsePlaceholdersSequence(DBSQL.$Placeholder ,i_Context ,true);
        }
        
        if ( !Help.isNull(v_PlaceholdersOrg) )
        {
            this.contextPlaceholders = Help.toReverse(v_PlaceholdersOrg);
            v_PlaceholdersOrg.clear();
            v_PlaceholdersOrg = null;
        }
        else
        {
            this.contextPlaceholders = new TablePartitionLink<String ,Integer>();
        }
        this.context = i_Context;
    }
    
    
    
    /**
     * 处理与解释自定义的上下文内容（仅在判定条件结果为真时才执行）
     * 
     * @author      ZhengWei(HY)
     * @createDate  2026-12-25
     * @version     v1.0
     *
     * @param io_Context  上下文类型的变量信息
     * @param io_Result   编排结果
     * @return            是否处理与解释成功
     */
    @SuppressWarnings("unchecked")
    public Exception handleContextByTrue(Map<String ,Object> io_Context)
    {
        if ( !Help.isNull(this.context) )
        {
            try
            {
                String v_Context = (String) ValueHelp.getValueReplace(this.context ,this.contextPlaceholders ,String.class ,"" ,io_Context);
                Map<String ,Object> v_ContextMap = (Map<String ,Object>) ValueHelp.getValue(v_Context ,Map.class ,null ,io_Context);
                io_Context.putAll(v_ContextMap);
                v_ContextMap.clear();
                v_ContextMap = null;
            }
            catch (Exception exce)
            {
                return exce;
            }
        }
        
        return null;
    }
    
    
    
    /**
     * 获取：比较器
     */
    public Comparer getComparer()
    {
        return comparer;
    }

    
    /**
     * 设置：比较器
     * 
     * @param i_Comparer 比较器
     */
    public void setComparer(Comparer i_Comparer)
    {
        this.comparer = i_Comparer;
    }
    
    
    /**
     * 获取参数类型的元类型
     * 
     * @author      ZhengWei(HY)
     * @createDate  2025-03-13
     * @version     v1.0
     *
     * @return
     */
    public Class<?> gatValueClass()
    {
        if ( !Help.isNull(this.valueClass) )
        {
            try
            {
                return Help.forName(this.valueClass);
            }
            catch (Exception exce)
            {
                throw new RuntimeException(exce);
            }
        }
        else
        {
            return null;
        }
    }
    
    
    /**
     * 获取：参数类型。参数为数值类型时生效
     */
    public String getValueClass()
    {
        return valueClass;
    }

    
    /**
     * 设置：参数类型。参数为数值类型时生效
     * 
     * @param i_ValueClass 参数类型。参数为数值类型时生效
     */
    public void setValueClass(String i_ValueClass)
    {
        this.valueClass = i_ValueClass;
    }


    /**
     * 获取：数值A、上下文变量A、XID标识A（支持xxx.yyy.www）
     */
    public String getValueXIDA()
    {
        return valueXIDA;
    }

    
    /**
     * 设置：数值A、变量A、XID标识A（支持xxx.yyy.www）
     * 
     * @param i_ValueXIDA 数值A、上下文变量A、XID标识A（支持xxx.yyy.www）
     */
    public void setValueXIDA(String i_ValueXIDA)
    {
        if ( CallFlow.isSystemXID(i_ValueXIDA) )
        {
            throw new IllegalArgumentException("XID[" + Help.NVL(this.xid) + ":" + Help.NVL(this.comment) + "]'s ValueXIDA[" + i_ValueXIDA + "] is SystemXID.");
        }
        
        PartitionMap<String ,Integer> v_PlaceholdersOrg = null;
        if ( !Help.isNull(i_ValueXIDA) )
        {
            v_PlaceholdersOrg = StringHelp.parsePlaceholdersSequence(DBSQL.$Placeholder ,i_ValueXIDA ,true);
        }
        
        if ( !Help.isNull(v_PlaceholdersOrg) )
        {
            this.valueXIDAPlaceholders = Help.toReverse(v_PlaceholdersOrg);
            v_PlaceholdersOrg.clear();
            v_PlaceholdersOrg = null;
        }
        else
        {
            this.valueXIDAPlaceholders = new TablePartitionLink<String ,Integer>();
        }
        this.valueXIDA = i_ValueXIDA;
    }

    
    /**
     * 获取：数值B、上下文变量B、XID标识B（支持xxx.yyy.www）
     */
    public String getValueXIDB()
    {
        return valueXIDB;
    }

    
    /**
     * 设置：数值B、上下文变量B、XID标识B（支持xxx.yyy.www）
     * 
     * @param i_ValueXIDB 数值B、上下文变量B、XID标识B（支持xxx.yyy.www）
     */
    public void setValueXIDB(String i_ValueXIDB)
    {
        if ( CallFlow.isSystemXID(i_ValueXIDB) )
        {
            throw new IllegalArgumentException("XID[" + Help.NVL(this.xid) + ":" + Help.NVL(this.comment) + "]'s ValueXIDB[" + i_ValueXIDB + "] is SystemXID.");
        }
        
        PartitionMap<String ,Integer> v_PlaceholdersOrg = null;
        if ( !Help.isNull(i_ValueXIDB) )
        {
            v_PlaceholdersOrg = StringHelp.parsePlaceholdersSequence(DBSQL.$Placeholder ,i_ValueXIDB ,true);
        }
        
        if ( !Help.isNull(v_PlaceholdersOrg) )
        {
            this.valueXIDBPlaceholders = Help.toReverse(v_PlaceholdersOrg);
            v_PlaceholdersOrg.clear();
            v_PlaceholdersOrg = null;
        }
        else
        {
            this.valueXIDBPlaceholders = new TablePartitionLink<String ,Integer>();
        }
        this.valueXIDB = i_ValueXIDB;
    }
    
    
    /**
     * 获取：主键标识
     */
    public String getId()
    {
        return id;
    }

    
    /**
     * 设置：主键标识
     * 
     * @param i_Id 主键标识
     */
    public void setId(String i_Id)
    {
        this.id = i_Id;
    }


    /**
     * 获取：全局惟一标识ID
     */
    public String getXid()
    {
        return xid;
    }

    
    /**
     * 设置：全局惟一标识ID
     * 
     * @param i_Xid 全局惟一标识ID
     */
    public void setXid(String i_Xid)
    {
        this.xid = i_Xid;
    }
    

    /**
     * 设置XJava池中对象的ID标识。此方法不用用户调用设置值，是自动的。
     * 
     * @param i_XJavaID
     */
    public void setXJavaID(String i_XJavaID)
    {
        this.xid = i_XJavaID;
    }
    
    
    /**
     * 获取XJava池中对象的ID标识。
     * 
     * @return
     */
    public String getXJavaID()
    {
        return this.xid;
    }
    
    
    /**
     * 注释。可用于日志的输出等帮助性的信息
     * 
     * @param i_Comment
     */
    public void setComment(String i_Comment)
    {
        this.comment = i_Comment;
    }
    
    
    /**
     * 注释。可用于日志的输出等帮助性的信息
     *
     * @return
     */
    public String getComment()
    {
        return this.comment;
    }
    
    
    /**
     * 转为Xml格式的内容
     * 
     * @author      ZhengWei(HY)
     * @createDate  2025-02-24
     * @version     v1.0
     *              v2.0  2025-08-15  添加：导出类型
     *
     * @param i_Level        层级。最小下标从0开始。
     *                           0表示每行前面有0个空格；
     *                           1表示每行前面有4个空格；
     *                           2表示每行前面有8个空格；
     * @param i_SuperTreeID  上级树ID
     * @param i_ExportType   导出类型
     * @return
     */
    @Override
    public String toXml(int i_Level ,String i_SuperTreeID ,ExportType i_ExportType)
    {
        StringBuilder v_Xml      = new StringBuilder();
        String        v_Level1   = "    ";
        String        v_LevelN   = i_Level <= 0 ? "" : StringHelp.lpad("" ,i_Level ,v_Level1);
        String        v_XName    = "conditionItem";
        String        v_NewSpace = "\n" + v_LevelN + v_Level1;
        
        if ( !Help.isNull(this.getXJavaID()) )
        {
            v_Xml.append("\n").append(v_LevelN).append(IToXml.toBeginID(v_XName ,this.getXJavaID()));
        }
        else
        {
            v_Xml.append("\n").append(v_LevelN).append(IToXml.toBegin(v_XName));
        }
        
        if ( !Help.isNull(this.comment) )
        {
            v_Xml.append(v_NewSpace).append(IToXml.toValue("comment" ,this.comment));
        }
        if ( !Help.isNull(this.context) )
        {
            v_Xml.append(v_NewSpace).append(IToXml.toValue("context" ,this.context ,v_NewSpace));
        }
        if ( this.valueClass != null )
        {
            v_Xml.append(v_NewSpace).append(IToXml.toValue("valueClass" ,this.gatValueClass().getName()));
        }
        if ( !Help.isNull(this.valueXIDA) )
        {
            v_Xml.append(v_NewSpace).append(IToXml.toValue("valueXIDA" ,this.valueXIDA));
        }
        if ( this.comparer != null && Comparer.Equal != this.comparer )
        {
            v_Xml.append(v_NewSpace).append(IToXml.toValue("comparer" ,this.comparer.getValue()));
        }
        if ( !Help.isNull(this.valueXIDB) )
        {
            v_Xml.append(v_NewSpace).append(IToXml.toValue("valueXIDB" ,this.valueXIDB));
        }
        
        v_Xml.append("\n").append(v_LevelN).append(IToXml.toEnd(v_XName));
        
        return v_Xml.toString();
    }
    
    
    /**
     * 解析为实时运行时的逻辑判定表达式
     * 
     * 注：禁止在此真的执行逻辑判定
     * 
     * @author      ZhengWei(HY)
     * @createDate  2025-02-20
     * @version     v1.0
     *
     * @param i_Context  上下文类型的变量信息
     * @return
     */
    public String toString(Map<String ,Object> i_Context)
    {
        StringBuilder v_Builder = new StringBuilder();
        
        if ( this.comparer != null )
        {
            Object   v_ValueA = null;
            Object   v_ValueB = null;
            Class<?> v_VClass = null;
            
            try
            {
                v_VClass = this.gatValueClass();
                v_ValueA = ValueHelp.getValueReplace(this.valueXIDA ,this.valueXIDAPlaceholders ,v_VClass ,null ,i_Context);
            }
            catch (Exception exce)
            {
                $Logger.error("ConditionItem[" + Help.NVL(this.xid) + ":" + Help.NVL(this.comment) + "]'s valueXIDA[" + this.valueXIDA + "] getValue error." ,exce);
                v_ValueA = "ERROR";
            }
            
            // B可以为空，表示判定A是否为空，或判定A是否为Boolean类型的真假
            if ( this.valueXIDB == null )
            {
                v_Builder.append(this.valueXIDA).append("[");
                v_Builder.append(ValueHelp.getExpression(v_ValueA));
                v_Builder.append("] ");
                
                if ( Comparer.Equal.equals(this.comparer) )
                {
                    v_Builder.append(this.comparer.getValue());
                    
                    if ( v_ValueA == null )
                    {
                        // 等于NULL
                        v_Builder.append(" NULL");
                    }
                    else if ( Boolean.class.equals(v_VClass) )
                    {
                        v_Builder.append(" TRUE");
                    }
                    else
                    {
                        v_Builder.append(" NULL");
                    }
                }
                else if ( Comparer.EqualNot.equals(this.comparer) )
                {
                    v_Builder.append(this.comparer.getValue());
                    
                    if ( v_ValueA == null )
                    {
                        // 不等于NULL
                        v_Builder.append(" NULL");
                    }
                    else if ( Boolean.class.equals(v_VClass) )
                    {
                        v_Builder.append(" TRUE");
                    }
                    else
                    {
                        v_Builder.append(" NULL");
                    }
                }
                else
                {
                    v_Builder.append("!= NULL");
                }
            }
            else
            {
                try
                {
                    v_ValueB = ValueHelp.getValueReplace(this.valueXIDB ,this.valueXIDBPlaceholders ,v_VClass ,null ,i_Context);
                }
                catch (Exception exce)
                {
                    $Logger.error("ConditionItem[" + Help.NVL(this.xid) + ":" + Help.NVL(this.comment) + "]'s valueXIDB[" + this.valueXIDB + "] getValue error." ,exce);
                    v_ValueB = "ERROR";
                }
                
                v_Builder.append(ValueHelp.getExpression(v_ValueA));
                v_Builder.append(" ").append(this.comparer.getValue()).append(" ");
                v_Builder.append(ValueHelp.getExpression(v_ValueB));
            }
        }
        
        return v_Builder.toString();
    }


    /**
     * 解析为逻辑表达式
     * 
     * 注：禁止在此真的执行逻辑判定
     *
     * @author      ZhengWei(HY)
     * @createDate  2025-02-19
     * @version     v1.0
     *
     * @return
     */
    @Override
    public String toString()
    {
        StringBuilder v_Builder = new StringBuilder();
        
        if ( this.comparer != null )
        {
            v_Builder.append(this.valueXIDA == null ? "NULL" : ValueHelp.getExpression(this.valueXIDA ,this.gatValueClass()));
            v_Builder.append(" ").append(this.comparer.getValue()).append(" ");
            v_Builder.append(this.valueXIDA == null ? "NULL" : ValueHelp.getExpression(this.valueXIDB ,this.gatValueClass()));
        }
        
        return v_Builder.toString();
    }
    
    
    /**
     * 仅仅创建一个新的实例，没有任何赋值
     * 
     * @author      ZhengWei(HY)
     * @createDate  2025-03-18
     * @version     v1.0
     *
     * @return
     */
    public Object newMy()
    {
        return new ConditionItem();
    }
    
    
    /**
     * 浅克隆，只克隆自己，不克隆路由。
     * 
     * 注：不克隆XID。
     * 
     * @author      ZhengWei(HY)
     * @createDate  2025-03-16
     * @version     v1.0
     *
     */
    public Object cloneMyOnly()
    {
        ConditionItem v_Clone = new ConditionItem();
        
        v_Clone.id         = this.id;
        v_Clone.comment    = this.comment;
        v_Clone.comparer   = this.comparer;
        v_Clone.valueClass = this.valueClass;
        v_Clone.valueXIDA  = this.valueXIDA;
        v_Clone.valueXIDB  = this.valueXIDB; 
        
        return v_Clone;
    }
    
    
    /**
     * 深度克隆编排元素
     * 
     * @author      ZhengWei(HY)
     * @createDate  2025-03-10
     * @version     v1.0
     *
     * @param io_Clone        克隆的复制品对象
     * @param i_ReplaceXID    要被替换掉的XID中的关键字（可为空）
     * @param i_ReplaceByXID  新的XID内容，替换为的内容（可为空）
     * @param i_AppendXID     替换后，在XID尾追加的内容（可为空）
     * @param io_XIDObjects   已实例化的XID对象。Map.key为XID值
     * @return
     */
    public void clone(Object io_Clone ,String i_ReplaceXID ,String i_ReplaceByXID ,String i_AppendXID ,Map<String ,ExecuteElement> io_XIDObjects)
    {
        ConditionItem v_Clone = (ConditionItem) io_Clone;
        
        v_Clone.xid        = this.cloneXID(this.xid ,i_ReplaceXID ,i_ReplaceByXID ,i_AppendXID);
        v_Clone.id         = this.id;
        v_Clone.comment    = this.comment;
        v_Clone.comparer   = this.comparer;
        v_Clone.valueClass = this.valueClass;
        v_Clone.valueXIDA  = this.valueXIDA;
        v_Clone.valueXIDB  = this.valueXIDB;
    }
    
}
